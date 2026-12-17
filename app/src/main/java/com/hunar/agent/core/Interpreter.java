package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The deterministic runner. Zero model calls. Every step is a named action against the pruned tree,
 * every guard is checked before the step it protects, and anything ambiguous stops the run.
 */
public final class Interpreter {
    public static final int MAX_STEPS = 18;
    public static final int MAX_RETRIES_PER_STEP = 1;

    public interface Ui {
        PruneResult snapshot();
        boolean launchApp(String pkg);
        boolean tap(PrunedNode node);
        boolean tapText(String text);
        boolean setText(PrunedNode node, String text);
        boolean hideKeyboard();
        boolean back();
        boolean scroll(PrunedNode node, boolean forward);
        boolean waitFor(Condition condition, int timeoutMs);

        /** Opens a link in whatever handles it. A tree that cannot do this says so by returning false. */
        default boolean openUrl(String url) { return false; }

        /** Turns a human app name ("Calculator") into a package, or returns the input unchanged. */
        default String resolveApp(String nameOrPkg) { return nameOrPkg; }

        /** Goes to the launcher home screen. */
        default boolean home() { return false; }
    }

    public interface Listener {
        void trace(String line);

        boolean confirm(String prompt);

        /** Structured version of the same line, for the thread UI. */
        default void onEvent(TraceEvent event) { }
    }

    public static final class Outcome {
        public boolean ok;
        public String failureKind;
        public String failureMessage;
        public FailureRecord failure;
        public int stepsRun;
        public int lastScreenRows;
        public final List<String> guardsFired = new ArrayList<String>();
        public final List<String> trace = new ArrayList<String>();
        public long startedAt = System.currentTimeMillis();
        public long endedAt;

        public long latencyMs() {
            return (endedAt <= 0 ? System.currentTimeMillis() : endedAt) - startedAt;
        }
    }

    private static final class Err {
        final String kind;
        final String stepId;
        final String message;
        final String dialogText;
        final String targetViewId;

        Err(String kind, String stepId, String message) {
            this(kind, stepId, message, null, null);
        }

        Err(String kind, String stepId, String message, String dialogText, String targetViewId) {
            this.kind = kind;
            this.stepId = stepId;
            this.message = message;
            this.dialogText = dialogText;
            this.targetViewId = targetViewId;
        }
    }

    private static final class Pick {
        PrunedNode node;
        Err err;
    }

    private static final class GuardRun {
        Err err;
        boolean retry;
    }

    private final java.util.Map<String, Integer> typeSlotIndex = new java.util.HashMap<String, Integer>();

    public Outcome run(SkillDoc skill, Map<String, String> slots, Ui ui, Listener l) {
        Outcome o = new Outcome();
        typeSlotIndex.clear();
        int ti = 0;
        for (Map<String, Object> st : skill.steps()) {
            if (ActionSpec.TYPE.equals(Y.str(st, "action", ""))) {
                typeSlotIndex.put(Y.str(st, "id", ""), Integer.valueOf(ti));
                ti++;
            }
        }
        if (skill == null || skill.steps().isEmpty()) {
            return fail(o, new Err(FailureRecord.UNKNOWN, "", "skill has no steps"));
        }
        List<String> missing = SlotBinder.missingRequired(skill.slots(), slots);
        if (!missing.isEmpty()) {
            return fail(o, new Err(FailureRecord.VERIFY_FAILED, "", "missing required slots: " + missing));
        }
        List<Map<String, Object>> steps = skill.steps();
        if (steps.size() > MAX_STEPS) {
            return fail(o, new Err(FailureRecord.UNKNOWN, "", "skill has " + steps.size() + " steps, over the " + MAX_STEPS + " step bound"));
        }
        PruneResult t = ui.snapshot();
        o.lastScreenRows = t == null ? 0 : t.prunedCount();
        String pkg = skill.targetPkg();
        if (!pkg.isEmpty() && !pkg.contains(".")) pkg = ui.resolveApp(pkg);
        pkg = pkg == null ? "" : pkg;
        if (!pkg.isEmpty() && (t == null || !pkg.equals(t.pkg))) {
            trace(o, l, "opening " + pkg);
            if (!ui.launchApp(pkg)) return fail(o, new Err(FailureRecord.APP_NOT_FOREGROUND, "", "could not open " + pkg));
            Condition fg = new Condition();
            fg.name = Conditions.APP_IN_FOREGROUND;
            fg.value = pkg;
            fg.timeoutMs = 6000;
            if (!ui.waitFor(fg, 6000)) return fail(o, new Err(FailureRecord.APP_NOT_FOREGROUND, "", pkg + " did not come to the front"));
        }

        for (Map<String, Object> step : steps) {
            String stepId = Y.str(step, "id", "s?");
            o.stepsRun++;
            GuardRun pre = runGuards(skill, stepId, "pre", slots, ui, l, o);
            if (pre.err != null) return fail(o, pre.err);
            ActionSpec spec = ActionSpec.from(step);
            trace(o, l, stepId + " " + spec.describe());
            long stepStart = System.currentTimeMillis();
            Err err = executeStep(skill, step, slots, ui, l, o);
            emit(l, new TraceEvent(TraceEvent.ACTION, stepId, spec.action,
                    spec.selector.isEmpty() ? (spec.value == null ? "" : spec.value) : spec.selector.describe(),
                    err == null ? "ok" : "stop", err == null, System.currentTimeMillis() - stepStart));
            if (err != null) return fail(o, err);
            GuardRun post = runGuards(skill, stepId, "post", slots, ui, l, o);
            if (post.err != null) return fail(o, post.err);
            if (post.retry) {
                trace(o, l, stepId + " retry after post-guard");
                err = executeStep(skill, step, slots, ui, l, o);
                if (err != null) return fail(o, err);
            }
        }

        for (Map<String, Object> c : skill.completion()) {
            Condition cond = Condition.from(c);
            fillCondition(cond, slots);
            if (Conditions.APP_IN_FOREGROUND.equals(cond.name) && cond.value != null
                    && !cond.value.contains(".")) {
                cond.value = ui.resolveApp(cond.value);
            }
            if (!ui.waitFor(cond, cond.timeoutMs)) {
                return fail(o, new Err(FailureRecord.COMPLETION_FAILED, lastStepId(skill), "completion check failed: " + cond.describe()));
            }
        }
        o.ok = true;
        o.endedAt = System.currentTimeMillis();
        trace(o, l, "done in " + o.latencyMs() + " ms");
        return o;
    }

    private GuardRun runGuards(SkillDoc skill, String stepId, String phase, Map<String, String> slots,
                               Ui ui, Listener l, Outcome o) {
        GuardRun r = new GuardRun();
        for (Map<String, Object> g : skill.guardsFor(stepId, phase)) {
            Condition when = Condition.from(Y.map(g, "when"));
            fillCondition(when, slots);
            PruneResult now = ui.snapshot();
            if (!Conditions.eval(when, now)) continue;
            String gid = Y.str(g, "id", "g?");
            trace(o, l, "guard " + gid + " fired: " + Y.str(g, "why", ""));
            o.guardsFired.add(gid);
            for (Map<String, Object> am : Y.maps(g, "do")) {
                ActionSpec a = ActionSpec.from(am);
                if (ActionSpec.RETRY_STEP.equals(a.action)) {
                    r.retry = true;
                    continue;
                }
                Err e = runAction(a, skill, slots, ui, l, o, stepId);
                if (e != null) {
                    r.err = new Err(e.kind, stepId, "guard " + gid + ": " + e.message);
                    return r;
                }
            }
            Map<String, Object> vm = Y.map(g, "verify");
            boolean verified = true;
            String verifyDesc = "";
            if (!vm.isEmpty()) {
                Condition v = Condition.from(vm);
                fillCondition(v, slots);
                verifyDesc = v.describe();
                if (!v.name.isEmpty()) verified = ui.waitFor(v, v.timeoutMs);
            }
            TraceEvent ge = new TraceEvent(TraceEvent.GUARD, gid, "guard", when.describe(),
                    verified ? "fired" : "verify failed", verified, 0);
            ge.detail = Y.str(g, "why", "") + (verified ? "" : " - verify did not pass: " + verifyDesc);
            emit(l, ge);
            if (!verified) {
                // Record this guard's failure, but let a later guard for the same step try too: a
                // narrower guard can still clear the snag. Only if nothing after it verifies does
                // the step stop.
                r.err = new Err(FailureRecord.VERIFY_FAILED, stepId, "guard " + gid + " verify did not pass: " + verifyDesc);
            } else {
                r.err = null;
            }
        }
        return r;
    }

    private Err executeStep(SkillDoc skill, Map<String, Object> step, Map<String, String> slots,
                            Ui ui, Listener l, Outcome o) {
        String stepId = Y.str(step, "id", "s?");
        Err e = runAction(ActionSpec.from(step), skill, slots, ui, l, o, stepId);
        if (e != null) return e;
        Condition wf = Condition.from(Y.map(step, "wait_for"));
        if (!wf.name.isEmpty() && !ui.waitFor(wf, wf.timeoutMs)) {
            if (Conditions.advisory(wf.name)) {
                // The screen was still moving when the wait ran out. The step itself already ran, so
                // this is worth one plain line in the thread and not worth stopping the job for.
                TraceEvent note = new TraceEvent(TraceEvent.NOTE, stepId, "settle", wf.describe(), "still moving", true, 0);
                note.detail = "the screen was still moving after that step, so I went on";
                emit(l, note);
                return null;
            }
            return new Err(FailureRecord.VERIFY_FAILED, stepId, "wait_for did not pass: " + wf.describe());
        }
        return null;
    }

    private Err runAction(ActionSpec a, SkillDoc skill, Map<String, String> slots, Ui ui, Listener l,
                          Outcome o, String stepId) {
        String id = stepId == null ? "" : stepId;
        if (SafetyGate.needsConfirm(a)) {
            trace(o, l, "confirmation required: " + a.describe());
            if (!l.confirm(SafetyGate.prompt(a))) return new Err(FailureRecord.CONFIRM_DENIED, id, "declined: " + a.describe());
        }
        String act = a.action == null ? "" : a.action;
        PruneResult t = ui.snapshot();

        if (ActionSpec.LAUNCH_APP.equals(act)) {
            String pkg = a.pkg != null ? a.pkg : (skill == null ? "" : skill.targetPkg());
            if (!pkg.contains(".")) pkg = ui.resolveApp(pkg);
            if (pkg == null || pkg.trim().isEmpty()) return new Err(FailureRecord.APP_NOT_FOREGROUND, id, "could not find that app on this phone");
            if (!ui.launchApp(pkg)) return new Err(FailureRecord.APP_NOT_FOREGROUND, id, "could not launch " + pkg);
            Condition fg = new Condition();
            fg.name = Conditions.APP_IN_FOREGROUND;
            fg.value = pkg;
            fg.timeoutMs = 6000;
            ui.waitFor(fg, 6000);
            return null;
        }
        if (ActionSpec.HIDE_KEYBOARD.equals(act)) {
            if (!ui.hideKeyboard()) return new Err(FailureRecord.VERIFY_FAILED, id, "keyboard did not hide");
            return null;
        }
        if (ActionSpec.BACK.equals(act)) {
            ui.back();
            return null;
        }
        if (ActionSpec.BACK_UNTIL.equals(act)) {
            // Climb out of whatever is in the way (search overlay, keyboard, sub-screen) until the
            // named words are on screen. Event-driven: waits for the text after every Back.
            String want = a.value != null ? a.value : (a.text != null ? a.text : (a.selector == null ? null : a.selector.text));
            if (want == null || want.trim().isEmpty()) {
                ui.back();
                return null;
            }
            int max = a.tries <= 0 ? 4 : a.tries;
            for (int i = 0; i < max; i++) {
                if (Conditions.hasText(ui.snapshot(), want)) return null;
                ui.back();
                Condition c = new Condition();
                c.name = Conditions.TEXT_PRESENT;
                c.value = want;
                c.timeoutMs = 1200;
                if (ui.waitFor(c, 1200)) return null;
            }
            return new Err(FailureRecord.TARGET_NOT_FOUND, id, "pressed back " + max + " times and \"" + want + "\" never appeared");
        }
        if (ActionSpec.HOME.equals(act)) {
            if (!ui.home()) return new Err(FailureRecord.UNKNOWN, id, "could not go to the home screen");
            return null;
        }
        if (ActionSpec.WAIT.equals(act)) {
            // Event-driven: settles when the screen has been quiet, never a blind sleep.
            Condition idle = new Condition();
            idle.name = Conditions.IDLE;
            idle.timeoutMs = a.timeoutMs;
            if (!a.selector.isEmpty()) {
                idle.name = Conditions.NODE_VISIBLE;
                idle.selector = a.selector;
            }
            ui.waitFor(idle, a.timeoutMs);
            return null;
        }
        if (ActionSpec.WAIT_FOR_NODE.equals(act)) {
            if (a.selector.isEmpty()) {
                // nothing named to wait for: the step's own wait_for decides, with its own timeout.
                // No fixed sleep anywhere in this path.
                return null;
            }
            Condition c = new Condition();
            c.name = Conditions.NODE_VISIBLE;
            c.selector = a.selector;
            c.timeoutMs = a.timeoutMs;
            if (!ui.waitFor(c, a.timeoutMs)) return new Err(FailureRecord.VERIFY_FAILED, id, "waited, field never appeared");
            return null;
        }
        if (ActionSpec.TAP_TEXT.equals(act) || ActionSpec.DISMISS_DIALOG.equals(act)) {
            String text = a.text != null ? a.text : SlotBinder.fill(a.value, slots);
            if (text == null && ActionSpec.DISMISS_DIALOG.equals(act)) text = dialogText(t);
            if (text == null) return new Err(FailureRecord.TARGET_NOT_FOUND, id, "no text to tap");
            Pick p = pickByText(t, text, id);
            if (p.err != null) return p.err;
            if (!ui.tap(p.node)) return new Err(FailureRecord.VERIFY_FAILED, id, "tap failed on \"" + text + "\"");
            return null;
        }
        if (ActionSpec.TAP.equals(act)) {
            Pick p = bind(t, a.selector, id, false, -1, l);
            if (p.err != null) return p.err;
            if (!ui.tap(p.node)) return new Err(FailureRecord.VERIFY_FAILED, id, "tap failed on " + a.selector.describe());
            return null;
        }
        if (ActionSpec.TYPE.equals(act)) {
            Integer si = typeSlotIndex.get(id);
            Pick p = bind(t, a.selector, id, true, si == null ? -1 : si.intValue(), l);
            if (p.err != null) return p.err;
            if (p.node.occluded) {
                return new Err(FailureRecord.IME_OCCLUSION, id, "soft keyboard covers " + a.selector.describe(), null, a.selector.viewId);
            }
            String value = SlotBinder.fill(a.value, slots);
            if (value == null) value = "";
            if (!ui.setText(p.node, value)) return new Err(FailureRecord.VERIFY_FAILED, id, "could not type into " + a.selector.describe());
            return null;
        }
        if (ActionSpec.OPEN_URL.equals(act)) {
            String url = SlotBinder.fill(a.value, slots);
            if (url == null || url.trim().isEmpty()) return new Err(FailureRecord.UNKNOWN, id, "no address to open");
            if (!ui.openUrl(url.trim())) return new Err(FailureRecord.TARGET_NOT_FOUND, id, "nothing on this phone would open " + url.trim());
            // Give the browser a chance to come to the front and stop loading before the next screen
            // read: an immediate snapshot would still show the screen we just left.
            Condition idle = new Condition();
            idle.name = Conditions.IDLE;
            idle.timeoutMs = 4000;
            ui.waitFor(idle, 4000);
            return null;
        }
        if (ActionSpec.SCROLL_UNTIL.equals(act)) {
            if (a.selector.isEmpty()) return new Err(FailureRecord.TARGET_NOT_FOUND, id, "scroll_until needs something to look for");
            int tries = a.tries <= 0 ? 4 : a.tries;
            for (int i = 0; i < tries; i++) {
                PruneResult now = ui.snapshot();
                PrunedNode hit = a.selector.pick(now);
                if (hit != null && !hit.occluded) return null;
                PrunedNode list = firstScrollable(now);
                if (list == null) break;
                ui.scroll(list, true);
            }
            PruneResult now = ui.snapshot();
            PrunedNode hit = a.selector.pick(now);
            if (hit != null && !hit.occluded) return null;
            return new Err(FailureRecord.TARGET_NOT_FOUND, id, "scrolled " + tries + " times, " + a.selector.describe() + " never appeared");
        }
        if (ActionSpec.READ.equals(act)) {
            String slot = a.value == null ? "" : a.value.trim();
            if (slot.startsWith("{{")) slot = slot.substring(2);
            if (slot.endsWith("}}")) slot = slot.substring(0, slot.length() - 2);
            if (slot.isEmpty()) return new Err(FailureRecord.UNKNOWN, id, "read needs a slot to fill");
            Pick p = bind(t, a.selector, id, false, -1, l);
            if (p.err != null) return p.err;
            String value = p.node.label();
            if (value == null || value.trim().isEmpty()) return new Err(FailureRecord.VERIFY_FAILED, id, "that row had no words to read");
            if (slots != null) slots.put(slot, value.trim());
            TraceEvent note = new TraceEvent(TraceEvent.NOTE, id, "read", a.selector.describe(), slot, true, 0);
            note.detail = "I read \"" + value.trim() + "\" into " + slot;
            emit(l, note);
            return null;
        }
        if (ActionSpec.SCROLL.equals(act)) {
            PrunedNode n = a.selector.isEmpty() ? firstScrollable(t) : a.selector.pick(t);
            if (n == null) return new Err(FailureRecord.TARGET_NOT_FOUND, id, "nothing scrollable");
            if (!ui.scroll(n, a.forward)) return new Err(FailureRecord.VERIFY_FAILED, id, "scroll failed");
            return null;
        }
        return new Err(FailureRecord.UNKNOWN, id, "unsupported action: " + act);
    }

    /** One action, for the slow path's bounded loop. Same safety gate as a compiled step. */
    public Outcome executeSingle(ActionSpec a, SkillDoc skill, Map<String, String> slots, Ui ui, Listener l) {
        Outcome o = new Outcome();
        o.stepsRun = 1;
        Err e = runAction(a, skill, slots, ui, l, o, "");
        if (e != null) return fail(o, e);
        o.ok = true;
        o.endedAt = System.currentTimeMillis();
        return o;
    }

    static void fillCondition(Condition c, Map<String, String> slots) {
        if (c == null || slots == null) return;
        if (c.value != null) c.value = SlotBinder.fill(c.value, slots);
        if (c.selector != null) {
            if (c.selector.text != null) c.selector.text = SlotBinder.fill(c.selector.text, slots);
            if (c.selector.textFallback != null) c.selector.textFallback = SlotBinder.fill(c.selector.textFallback, slots);
        }
    }

    /**
     * Resolve through ElementBinder first, so a first run on an unknown build of the app can bind to
     * what is actually on screen. A non-id binding is announced in the thread rather than done silently.
     */
    private Pick bind(PruneResult t, Selector s, String stepId, boolean editable, int slotIndex, Listener l) {
        ElementBinder.Binding b = ElementBinder.bind(s, t, editable, slotIndex);
        Pick p = new Pick();
        if (b.found()) {
            p.node = b.node;
            if (!b.exact()) {
                TraceEvent note = new TraceEvent(TraceEvent.NOTE, stepId, "bound",
                        s == null ? "" : s.describe(), b.how, true, 0);
                note.detail = b.note;
                emit(l, note);
            }
            return p;
        }
        return pick(t, s, stepId, editable ? "type into" : "tap");
    }

    private Pick pick(PruneResult t, Selector s, String stepId, String what) {
        Pick p = new Pick();
        if (s == null || s.isEmpty()) {
            p.err = new Err(FailureRecord.TARGET_NOT_FOUND, stepId, "step has no selector");
            return p;
        }
        int count = s.matchCount(t);
        PrunedNode node = s.pick(t);
        if (node != null) {
            p.node = node;
            return p;
        }
        if (count == 0) {
            String d = dialogText(t);
            if (d != null) {
                p.err = new Err(FailureRecord.DIALOG_BLOCKING, stepId, "cannot " + what + " " + s.describe() + ": \"" + d + "\" is in the way", d, s.viewId);
            } else {
                p.err = new Err(FailureRecord.TARGET_NOT_FOUND, stepId, "cannot " + what + " " + s.describe() + ": not on screen", null, s.viewId);
            }
            return p;
        }
        p.err = new Err(FailureRecord.AMBIGUOUS_MATCH, stepId, count + " nodes match " + s.describe() + ", refusing to guess");
        return p;
    }

    private Pick pickByText(PruneResult t, String text, String stepId) {
        Pick p = new Pick();
        List<PrunedNode> hits = t.find(text, false);
        if (hits.isEmpty()) hits = t.find(text, true);
        List<PrunedNode> usable = new ArrayList<PrunedNode>();
        for (PrunedNode n : hits) if (n.enabled && !n.occluded) usable.add(n);
        if (usable.size() == 1) {
            p.node = usable.get(0);
            return p;
        }
        if (usable.isEmpty() && hits.size() == 1) {
            p.node = hits.get(0);
            return p;
        }
        if (usable.isEmpty()) {
            p.err = new Err(FailureRecord.TARGET_NOT_FOUND, stepId, "no button labelled \"" + text + "\"");
        } else {
            p.err = new Err(FailureRecord.AMBIGUOUS_MATCH, stepId, usable.size() + " buttons match \"" + text + "\", refusing to guess");
        }
        return p;
    }

    private static PrunedNode firstScrollable(PruneResult t) {
        for (PrunedNode n : t.nodes) if (n.scrollable) return n;
        return null;
    }

    static String dialogText(PruneResult t) {
        if (t == null) return null;
        for (PrunedNode n : t.nodes) {
            if (n.dialog && !n.label().isEmpty()) return n.label();
        }
        return null;
    }

    private static String lastStepId(SkillDoc skill) {
        List<Map<String, Object>> steps = skill.steps();
        return steps.isEmpty() ? "" : Y.str(steps.get(steps.size() - 1), "id", "");
    }

    static void emit(Listener l, TraceEvent e) {
        if (l != null) l.onEvent(e);
    }

    private Outcome fail(Outcome o, Err e) {
        o.ok = false;
        o.failureKind = e.kind;
        o.failureMessage = e.message;
        FailureRecord f = new FailureRecord(e.kind, e.stepId, e.message);
        f.dialogText = e.dialogText;
        f.targetViewId = e.targetViewId;
        o.failure = f;
        o.endedAt = System.currentTimeMillis();
        o.trace.add("FAILED " + e.kind + ": " + e.message);
        if (!o.guardsFired.isEmpty()) {
            TraceEvent note = new TraceEvent(TraceEvent.NOTE, e.stepId, "guard", o.guardsFired.get(o.guardsFired.size() - 1), "did not clear it", false, 0);
            note.detail = "guard fired, then the step still stopped: " + e.kind + " - " + e.message;
            o.trace.add(note.detail);
        }
        TraceEvent pe = new TraceEvent(TraceEvent.PAUSE, e.stepId, "pause", e.kind, "stop", false, 0);
        pe.detail = e.message;
        return o;
    }

    private static void trace(Outcome o, Listener l, String line) {
        o.trace.add(line);
        if (l != null) l.trace(line);
    }
}
