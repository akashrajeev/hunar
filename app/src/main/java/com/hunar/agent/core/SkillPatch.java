package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One change to a skill, in the shape a plain correction can produce.
 *
 * A guard is the smallest of these: it acts before or after a step that already exists. The others
 * change the steps themselves, because on an app nobody has written for, the correction a person
 * gives is usually about the flow and not about a popup:
 *
 *   guard         act around a step (the original patch, unchanged)
 *   set_selector  the thing has different words on it than the step expected
 *   insert_step   one more tap is needed before this step
 *   drop_step     this step is not part of the job
 *
 * Every op is additive or narrowly targeted, every one is validated before it can be staged, and
 * every one is shown to the person as YAML before it is kept. Nothing here rewrites a whole skill.
 */
public final class SkillPatch {

    public static final String GUARD = "guard";
    public static final String SET_SELECTOR = "set_selector";
    public static final String INSERT_STEP = "insert_step";
    public static final String DROP_STEP = "drop_step";

    public String op = GUARD;
    public String targetStepId = "";
    public String text;
    public String why = "";
    public String source = "rule";
    public String failureKind = "";
    /** Only used when the op is a guard. */
    public GuardPatch guard;

    public SkillPatch() {}

    public static SkillPatch ofGuard(GuardPatch g) {
        SkillPatch p = new SkillPatch();
        p.op = GUARD;
        p.guard = g;
        p.targetStepId = g == null ? "" : g.targetStepId;
        p.why = g == null ? "" : g.whySummary;
        p.source = g == null ? "rule" : g.source;
        p.failureKind = g == null ? "" : g.failureKind;
        return p;
    }

    public static SkillPatch of(String op, String stepId, String text, String why) {
        SkillPatch p = new SkillPatch();
        p.op = op;
        p.targetStepId = stepId == null ? "" : stepId;
        p.text = text;
        p.why = why == null ? "" : why;
        return p;
    }

    /** Accepts both the guard-only JSON an older model returns and the wider shape. */
    public static SkillPatch fromJson(Map<String, Object> m) {
        if (m == null) return null;
        String op = Y.str(m, "op", GUARD);
        if (op == null || op.trim().isEmpty()) op = GUARD;
        if (GUARD.equals(op)) {
            GuardPatch g = GuardPatch.fromJson(m);
            if (g.targetStepId.isEmpty()) g.targetStepId = Y.str(m, "target_step_id", "");
            return ofGuard(g);
        }
        SkillPatch p = of(op, Y.str(m, "target_step_id", ""), Y.str(m, "text", null),
                Y.str(m, "why_summary", ""));
        p.source = "model";
        p.failureKind = Y.str(m, "failure_kind", "");
        return p;
    }

    /**
     * Reads a correction without a model. The rules are deliberately narrow: each one fires on words
     * a person actually uses, and when none of them fits it falls back to the guard compiler rather
     * than inventing a step.
     */
    public static SkillPatch fromText(String fixText, FailureRecord f, SkillDoc skill) {
        String fix = fixText == null ? "" : fixText.trim();
        String lower = fix.toLowerCase();
        String stepId = f == null ? "" : f.stepId;
        String quoted = HeuristicCompiler.quotedTarget(fix);

        boolean wantsDrop = contains(lower, "skip that", "skip it", "don't tap", "dont tap", "do not tap",
                "not that one", "no need", "leave that out", "drop that");
        boolean wantsInsert = quoted != null && contains(lower, "first", "before", "then tap", "start by");
        boolean wantsRename = quoted != null && contains(lower, "called", "says", "labeled", "labelled",
                "named", "instead of", "actually", "it is", "it's");

        if (wantsDrop && stepId != null && !stepId.isEmpty()) {
            SkillPatch p = of(DROP_STEP, stepId, null,
                    "failed once: \"" + shortStep(skill, stepId) + "\" is not part of this job, so I took it out");
            p.failureKind = f == null ? "" : f.kind;
            return p;
        }
        if (wantsRename && !wantsInsert) {
            SkillPatch p = of(SET_SELECTOR, stepId, quoted,
                    "failed once: the thing on screen says \"" + quoted + "\", so the step now looks for that");
            p.failureKind = f == null ? "" : f.kind;
            return p;
        }
        if (wantsInsert) {
            SkillPatch p = of(INSERT_STEP, stepId, quoted,
                    "failed once: \"" + quoted + "\" has to happen before that step, so I put it in front");
            p.failureKind = f == null ? "" : f.kind;
            return p;
        }
        return ofGuard(HeuristicCompiler.compile(fixText, f, skill));
    }

    /** What this patch is, in one word, for the card's footnote and the ledger. */
    public String label() {
        if (GUARD.equals(op)) return "guard";
        if (SET_SELECTOR.equals(op)) return "step changed";
        if (INSERT_STEP.equals(op)) return "step added";
        if (DROP_STEP.equals(op)) return "step removed";
        return op;
    }

    public List<String> problems(SkillDoc skill) {
        List<String> out = new ArrayList<String>();
        if (skill == null) { out.add("no skill to change"); return out; }
        if (GUARD.equals(op)) {
            if (guard == null) { out.add("empty guard patch"); return out; }
            out.addAll(PatchValidator.problems(guard, skill));
            return out;
        }
        if (!SET_SELECTOR.equals(op) && !INSERT_STEP.equals(op) && !DROP_STEP.equals(op)) {
            out.add("unknown change: " + op);
            return out;
        }
        if (targetStepId == null || targetStepId.isEmpty()) {
            out.add("no step named to change");
            return out;
        }
        Map<String, Object> step = skill.stepById(targetStepId);
        if (step == null) {
            out.add("step " + targetStepId + " is not in this skill");
            return out;
        }
        if (DROP_STEP.equals(op)) {
            if (ActionSpec.LAUNCH_APP.equals(Y.str(step, "action", ""))) out.add("the opening step cannot be dropped");
            if (skill.steps().size() <= 2) out.add("that would leave the job with nothing in it");
            return out;
        }
        if (text == null || text.trim().isEmpty()) {
            out.add("no words to look for");
            return out;
        }
        if (INSERT_STEP.equals(op) && skill.steps().size() >= Interpreter.MAX_STEPS) {
            out.add("the runner is bounded to " + Interpreter.MAX_STEPS + " steps and this job already has "
                    + skill.steps().size());
        }
        if (why == null || why.trim().isEmpty()) out.add("no why recorded");
        return out;
    }

    public boolean ok(SkillDoc skill) { return problems(skill).isEmpty(); }

    /** Copy-on-write: a new root with the change applied and the version bumped. */
    public Map<String, Object> applyTo(Map<String, Object> root) {
        if (GUARD.equals(op)) {
            int n = Y.maps(root, "guards").size();
            return guard.applyTo(root, "g" + (n + 1));
        }
        Map<String, Object> copy = GuardPatch.copy(root);
        List<Object> steps = new ArrayList<Object>(Y.list(copy, "steps"));
        int at = -1;
        for (int i = 0; i < steps.size(); i++) {
            if (targetStepId.equals(Y.str(Json.asMap(steps.get(i)), "id", ""))) { at = i; break; }
        }
        if (at < 0) return copy;
        if (SET_SELECTOR.equals(op)) {
            Map<String, Object> step = Json.asMap(steps.get(at));
            Map<String, Object> sel = Y.map("text", text.trim());
            step.put("selector", sel);
            steps.set(at, step);
        } else if (INSERT_STEP.equals(op)) {
            Map<String, Object> fresh = Y.map(
                    "id", freshId(copy),
                    "action", ActionSpec.TAP,
                    "net", "none",
                    "selector", Y.map("text", text.trim()),
                    "wait_for", Y.map("condition", Conditions.IDLE, "timeout_ms", Integer.valueOf(1500)));
            steps.add(at, fresh);
        } else if (DROP_STEP.equals(op)) {
            steps.remove(at);
            List<Object> guards = new ArrayList<Object>();
            for (Map<String, Object> g : Y.maps(copy, "guards")) {
                if (!targetStepId.equals(Y.str(g, "attached_to", ""))) guards.add(g);
            }
            copy.put("guards", guards);
        }
        copy.put("steps", steps);
        copy.put("version", Integer.valueOf(Y.i(copy, "version", 1) + 1));
        return copy;
    }

    /** The changed piece, exactly as it will land in the file. */
    public String preview() {
        if (GUARD.equals(op)) return guard == null ? "" : guard.diffPreview();
        Map<String, Object> m = Y.map();
        m.put("op", op);
        m.put("step", targetStepId);
        if (text != null) m.put("text", text);
        return SkillYaml.dump(m).trim();
    }

    static String freshId(Map<String, Object> root) {
        java.util.Set<String> used = new java.util.HashSet<String>();
        for (Map<String, Object> s : Y.maps(root, "steps")) used.add(Y.str(s, "id", ""));
        for (int i = 1; i < 100; i++) if (!used.contains("ins" + i)) return "ins" + i;
        return "ins";
    }

    static String shortStep(SkillDoc skill, String stepId) {
        Map<String, Object> s = skill == null ? null : skill.stepById(stepId);
        if (s == null) return stepId;
        Selector sel = Selector.from(Y.map(s, "selector"));
        String label = sel.text != null ? sel.text : (sel.hint != null ? sel.hint : sel.desc);
        if (label != null) return label;
        return Y.str(s, "action", stepId);
    }

    static boolean contains(String hay, String... needles) {
        for (String n : needles) if (hay.contains(n)) return true;
        return false;
    }
}
