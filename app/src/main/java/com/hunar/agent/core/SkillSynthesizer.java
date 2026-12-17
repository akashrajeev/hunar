package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns one recorded run on an unseen app into a skill file.
 *
 * This is what makes "a job it has never seen" possible without hand-written YAML: the slow path
 * walks the app once, this writes down what it did as steps, and from then on the deterministic
 * runner replays them with no model. Nothing here invents a selector. Every target comes from a
 * node that was actually on screen, and every typed literal becomes a slot with that literal as its
 * default, so the same skill can be re-run with different values.
 *
 * It refuses rather than guesses: a trace with no usable step, or one longer than the runner's
 * step bound, comes back as a problem to say out loud instead of a skill that will stop halfway.
 */
public final class SkillSynthesizer {

    public static final String ORIGIN = "learned";

    private SkillSynthesizer() {}

    public static final class Result {
        public SkillDoc skill;
        public String problem = "";
        public int stepCount;
        public final List<String> slotNames = new ArrayList<String>();

        public boolean ok() { return skill != null; }
    }

    /**
     * @param goal     the user's words, kept as the title and the trigger phrase
     * @param pkg      the app the run happened in
     * @param appLabel a human name for that app, used in the sentences the app speaks
     * @param trace    the actions the slow path actually took, in order
     * @param doneText something on screen that proves the job finished; may be empty
     */
    public static Result fromTrace(String goal, String pkg, String appLabel,
                                   List<RecordedStep> trace, String doneText) {
        Result r = new Result();
        List<RecordedStep> usable = new ArrayList<RecordedStep>();
        if (trace != null) for (RecordedStep s : trace) if (s != null && s.usable()) usable.add(s);
        if (usable.isEmpty()) {
            r.problem = "nothing in that run could be written down as a step";
            return r;
        }
        // Pick the package the skill opens first: a recorded launch_app wins (cross-app jobs start by
        // opening an app), then the app the walk began in; a pure browser job starts with open_url
        // and needs no launch at all.
        String first = pkg == null || pkg.trim().isEmpty() ? "" : pkg.trim();
        boolean sawLaunch = false;
        boolean sawUrl = false;
        for (RecordedStep s : usable) {
            if (ActionSpec.LAUNCH_APP.equals(s.action) && s.pkg != null && !s.pkg.trim().isEmpty()) {
                if (!sawLaunch) { first = s.pkg.trim(); sawLaunch = true; }
            }
            if (ActionSpec.OPEN_URL.equals(s.action)) sawUrl = true;
        }
        if (!sawLaunch && sawUrl) first = "";
        // A cross-app job ends in the last app it opened, so that is the app the completion check
        // (and the person) should expect in the foreground at the end.
        String lastApp = first;
        for (RecordedStep s : usable) {
            if (ActionSpec.LAUNCH_APP.equals(s.action) && s.pkg != null && !s.pkg.trim().isEmpty()) lastApp = s.pkg.trim();
        }

        // Count the steps that will actually be written: same-app launches fold into the opening step.
        int written = 0;
        for (RecordedStep s : usable) {
            if (ActionSpec.LAUNCH_APP.equals(s.action) && first.equals(s.pkg == null ? "" : s.pkg.trim())) continue;
            written++;
        }
        // One step is the launch, which the runner does itself, so the bound is what is left.
        int room = Interpreter.MAX_STEPS - (first.isEmpty() ? 0 : 1);
        if (written > room) {
            r.problem = "that job took " + written + " steps and the runner is bounded to "
                    + Interpreter.MAX_STEPS + ", so I would write a skill that stops halfway";
            return r;
        }

        String id = slug(goal);
        String title = titleFrom(goal, id);
        Map<String, Object> slots = new LinkedHashMap<String, Object>();
        Map<String, Integer> slotUse = new LinkedHashMap<String, Integer>();
        List<Object> steps = new ArrayList<Object>();

        if (!first.isEmpty()) {
            Map<String, Object> launch = Y.map(
                    "id", "s1",
                    "action", ActionSpec.LAUNCH_APP,
                    "package", first,
                    "net", "none",
                    "wait_for", Y.map("condition", Conditions.IDLE, "timeout_ms", Integer.valueOf(4000)));
            steps.add(launch);
        }

        int n = steps.size() + 1;
        for (RecordedStep s : usable) {
            if (ActionSpec.LAUNCH_APP.equals(s.action)) {
                String p = s.pkg == null ? "" : s.pkg.trim();
                if (p.isEmpty() || first.equals(p)) continue; // already opened by the opening step
                Map<String, Object> open = Y.map("id", "s" + n, "action", ActionSpec.LAUNCH_APP,
                        "package", p, "net", "none",
                        "wait_for", Y.map("condition", Conditions.IDLE, "timeout_ms", Integer.valueOf(4000)));
                steps.add(open);
                n++;
                continue;
            }
            Map<String, Object> step = Y.map("id", "s" + n, "action", s.action, "net", "none");
            Selector sel = s.selector();
            if (!sel.isEmpty()) step.put("selector", sel.toMap());
            if (ActionSpec.OPEN_URL.equals(s.action)) {
                step.put("value", s.value == null ? "" : s.value.trim());
                step.put("net", "fetch");
            }
            if (ActionSpec.TYPE.equals(s.action)) {
                String slot = slotNameFor(s.fieldLabel, s.text, s.desc, n);
                if (slotUse.containsKey(slot)) slot = slot + "_" + n;
                slotUse.put(slot, Integer.valueOf(n));
                step.put("value", "{{" + slot + "}}");
                Map<String, Object> spec = Y.map("type", "text", "required", Boolean.FALSE);
                if (s.value != null && !s.value.trim().isEmpty()) spec.put("default", s.value);
                slots.put(slot, spec);
                r.slotNames.add(slot);
            }
            if (ActionSpec.READ.equals(s.action)) {
                String slot = slug(s.slot == null ? "" : s.slot);
                if (slot.equals("learned_job") || slot.isEmpty()) slot = "value";
                if (slotUse.containsKey(slot)) slot = slot + "_" + n;
                slotUse.put(slot, Integer.valueOf(n));
                step.put("value", "{{" + slot + "}}");
                if (!slots.containsKey(slot)) {
                    slots.put(slot, Y.map("type", "text", "required", Boolean.FALSE, "default", ""));
                }
                r.slotNames.add(slot);
            }
            step.put("wait_for", Y.map("condition", Conditions.IDLE, "timeout_ms", Integer.valueOf(1500)));
            steps.add(step);
            n++;
        }
        r.stepCount = steps.size();

        List<Object> completion = new ArrayList<Object>();
        if (doneText != null && !doneText.trim().isEmpty()) {
            completion.add(Y.map("condition", Conditions.TEXT_PRESENT, "value", doneText.trim(),
                    "timeout_ms", Integer.valueOf(4000)));
        } else if (!lastApp.isEmpty()) {
            completion.add(Y.map("condition", Conditions.APP_IN_FOREGROUND, "value", lastApp,
                    "timeout_ms", Integer.valueOf(4000)));
        } else if (sawUrl) {
            completion.add(Y.map("condition", Conditions.IDLE, "timeout_ms", Integer.valueOf(1500)));
        } else {
            r.problem = "I have nothing on screen that proves the job finished";
            return r;
        }

        Map<String, Object> root = Y.map(
                "skill_id", id,
                "title", title,
                "origin", ORIGIN,
                "version", Integer.valueOf(1),
                "target_app", Y.map("package", first, "tested_version_code", Long.valueOf(0)),
                "triggers", Y.map("voice_phrases", Y.list(goal == null ? title : goal.trim().toLowerCase()),
                        "notification_pkg", ""),
                "slots", slots,
                "steps", steps,
                "guards", Y.list(),
                "completion_check", completion,
                "on_fail", Y.map("action", "halt_notify_and_rollback", "fallback_version", Integer.valueOf(0)),
                "learned_from", Y.map("steps_recorded", Integer.valueOf(usable.size()),
                        "path", "slow", "model_at_replay", Boolean.FALSE));
        if (appLabel != null && !appLabel.trim().isEmpty()) root.put("app_label", appLabel.trim());

        SkillDoc doc = new SkillDoc(root);
        // A synthesized skill goes through the same door as any other: it has to read back and every
        // name it uses has to be one the runner knows.
        List<String> problems = problems(doc);
        if (!problems.isEmpty()) {
            r.problem = problems.toString();
            return r;
        }
        r.skill = doc;
        return r;
    }

    /** What the approval card shows: the steps and slots, not the whole file. */
    public static String preview(SkillDoc d) {
        Map<String, Object> m = Y.map();
        m.put("steps", Y.list(d.steps().toArray()));
        if (!d.slots().isEmpty()) m.put("slots", d.slots());
        m.put("completion_check", Y.list(d.completion().toArray()));
        String out = SkillYaml.dump(m);
        return out.length() > 1400 ? out.substring(0, 1400).trim() + "\n..." : out;
    }

    /** The checks a written skill has to pass before it is worth saving. */
    public static List<String> problems(SkillDoc d) {
        List<String> out = new ArrayList<String>();
        if (d == null) { out.add("no skill"); return out; }
        if (d.id().isEmpty()) out.add("no skill id");
        if (d.steps().isEmpty()) out.add("no steps");
        if (d.steps().size() > Interpreter.MAX_STEPS) out.add("more than " + Interpreter.MAX_STEPS + " steps");
        if (d.completion().isEmpty()) out.add("no completion check");
        Set<String> ids = new LinkedHashSet<String>();
        for (Map<String, Object> s : d.steps()) {
            String sid = Y.str(s, "id", "");
            if (sid.isEmpty()) out.add("a step has no id");
            else if (!ids.add(sid)) out.add("two steps share the id " + sid);
            String act = Y.str(s, "action", "");
            if (!ActionSpec.known(act)) out.add("unknown action " + act);
            String wait = Y.str(Y.map(s, "wait_for"), "condition", "");
            if (!wait.isEmpty() && !Conditions.known(wait)) out.add("unknown condition " + wait);
        }
        for (Map<String, Object> c : d.completion()) {
            String name = Y.str(c, "condition", "");
            if (!Conditions.known(name)) out.add("unknown completion condition " + name);
        }
        SkillDoc round = SkillDoc.parse(d.toYaml());
        if (!round.id().equals(d.id()) || round.steps().size() != d.steps().size()) out.add("does not read back as written");
        return out;
    }

    /** book a train to kochi -> book_a_train_to_kochi */
    public static String slug(String goal) {
        String s = goal == null ? "" : goal.toLowerCase().trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) sb.append(c);
            else if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '_') sb.append('_');
        }
        String out = sb.toString();
        while (out.endsWith("_")) out = out.substring(0, out.length() - 1);
        if (out.length() > 40) {
            out = out.substring(0, 40);
            int cut = out.lastIndexOf('_');
            if (cut > 10) out = out.substring(0, cut);
        }
        return out.isEmpty() ? "learned_job" : out;
    }

    static String titleFrom(String goal, String fallbackId) {
        String g = goal == null ? "" : goal.trim();
        if (g.isEmpty()) g = fallbackId.replace('_', ' ');
        if (g.length() > 80) g = g.substring(0, 77).trim() + "...";
        return Character.toUpperCase(g.charAt(0)) + g.substring(1);
    }

    /** The words on the field, cleaned into a slot name: "From station" -> from_station. */
    static String slotNameFor(String fieldLabel, String text, String desc, int index) {
        String base = fieldLabel;
        if (base == null || base.trim().isEmpty()) base = text;
        if (base == null || base.trim().isEmpty()) base = desc;
        String slugged = slug(base);
        if (slugged.equals("learned_job")) return "field" + index;
        return slugged;
    }
}
