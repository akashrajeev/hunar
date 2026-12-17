package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The bounded slow path: at most five actions, one JSON action per model turn,
 * and it stops on ambiguity instead of tapping something plausible.
 */
public final class SlowPathAgent {
    public static final int MAX_ACTIONS = 5;
    /** A job being learned walks further than a guard being compiled: a flow is not five taps. */
    public static final int MAX_LEARN_ACTIONS = 14;

    public static final class Result {
        public boolean ok;
        public int actions;
        public FailureRecord failure;
        public String transcript = "";
        /** True when the model said the job was finished rather than running out of moves. */
        public boolean reachedGoal;
        /** Every action that actually ran, in order, in the shape a skill can be written from. */
        public final List<RecordedStep> recorded = new ArrayList<RecordedStep>();
    }

    private final Interpreter interpreter = new Interpreter();

    public Result explore(String goal, SkillDoc skill, Map<String, String> slots, Interpreter.Ui ui,
                          InferenceEngine engine, Interpreter.Listener l) {
        return explore(goal, skill, slots, ui, engine, l, MAX_ACTIONS);
    }

    public Result explore(String goal, SkillDoc skill, Map<String, String> slots, Interpreter.Ui ui,
                          InferenceEngine engine, Interpreter.Listener l, int maxActions) {
        Result r = new Result();
        if (engine == null) {
            r.failure = new FailureRecord(FailureRecord.NO_ENGINE, "", "no inference engine configured");
            return r;
        }
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < maxActions; i++) {
            PruneResult t = ui.snapshot();
            String prompt = buildPrompt(goal, t, i, maxActions);
            String reply;
            try {
                reply = engine.complete(prompt, 512);
            } catch (Exception e) {
                r.failure = new FailureRecord(FailureRecord.NO_ENGINE, "", "engine error: " + e.getMessage());
                return r;
            }
            log.append("turn ").append(i + 1).append(": ").append(reply == null ? "" : reply.trim()).append('\n');
            Map<String, Object> action = Json.parseObjectLoose(reply);
            if (action == null) {
                r.failure = new FailureRecord(FailureRecord.UNKNOWN, "", "model did not return a JSON action");
                r.transcript = log.toString();
                return r;
            }
            String name = Y.str(action, "action", "");
            if ("give_up".equals(name) || name.isEmpty()) {
                r.failure = new FailureRecord(FailureRecord.UNKNOWN, "", "model stopped: " + Y.str(action, "why", name));
                r.transcript = log.toString();
                return r;
            }
            if ("done".equals(name)) {
                r.reachedGoal = true;
                r.failure = new FailureRecord(FailureRecord.UNKNOWN, "", "model stopped: " + Y.str(action, "why", name));
                r.transcript = log.toString();
                return r;
            }
            ActionSpec a = toActionSpec(action);
            // Written down before it runs, from the screen it was chosen against.
            RecordedStep rs = capture(a, t);
            r.actions++;
            Interpreter.Outcome o = interpreter.executeSingle(a, skill, slots, ui, l);
            if (!o.ok) {
                r.failure = o.failure;
                r.transcript = log.toString();
                return r;
            }
            if (rs.usable()) r.recorded.add(rs);
        }
        r.failure = new FailureRecord(FailureRecord.UNKNOWN, "", "hit the " + maxActions + " action bound without finishing");
        r.transcript = log.toString();
        return r;
    }

    static ActionSpec toActionSpec(Map<String, Object> m) {
        ActionSpec a = new ActionSpec();
        String name = Y.str(m, "action", "");
        a.action = name;
        String viewId = Y.str(m, "view_id", Y.str(m, "id", null));
        String text = Y.str(m, "text", null);
        if (viewId != null) a.selector = Selector.byViewId(viewId);
        else if (text != null) a.selector = Selector.byText(text);
        a.text = text;
        a.value = Y.str(m, "value", null);
        a.timeoutMs = Y.i(m, "timeout_ms", 2500);
        return a;
    }

    /**
     * What the action actually landed on, taken from the screen it was chosen against. The label is
     * preferred over the resource id, because an id belongs to one build of one app.
     */
    static RecordedStep capture(ActionSpec a, PruneResult t) {
        RecordedStep r = RecordedStep.of(a == null ? "" : a.action);
        if (a == null) return r;
        r.value = a.value;
        PrunedNode node = null;
        if (t != null && a.selector != null && !a.selector.isEmpty()) node = a.selector.pick(t);
        if (node == null && t != null && a.text != null) {
            List<PrunedNode> hits = t.find(a.text, false);
            if (hits.isEmpty()) hits = t.find(a.text, true);
            if (hits.size() == 1) node = hits.get(0);
        }
        if (node != null) {
            r.text = blankToNull(node.text);
            r.desc = blankToNull(node.desc);
            r.hint = blankToNull(node.hint);
            if (r.text == null && r.desc == null && r.hint == null) r.viewId = blankToNull(node.viewId);
            String label = blankToNull(node.hint);
            if (label == null) label = blankToNull(node.desc);
            if (label == null) label = blankToNull(node.text);
            r.fieldLabel = label;
            return r;
        }
        r.text = blankToNull(a.text);
        if (a.selector != null) {
            r.desc = blankToNull(a.selector.desc);
            r.hint = blankToNull(a.selector.hint);
            if (r.text == null && r.desc == null && r.hint == null) r.viewId = blankToNull(a.selector.viewId);
        }
        return r;
    }

    static String blankToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    public static String buildPrompt(String goal, PruneResult t, int turn) {
        return buildPrompt(goal, t, turn, MAX_ACTIONS);
    }

    public static String buildPrompt(String goal, PruneResult t, int turn, int maxActions) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are the planner inside an Android automation agent. ");
        sb.append("You see one pruned screen tree. Reply with exactly one JSON object, no prose.\n");
        sb.append("Allowed: {\"action\":\"tap\",\"view_id\":\"...\"} | {\"action\":\"tap\",\"text\":\"...\"} | ");
        sb.append("{\"action\":\"type\",\"view_id\":\"...\",\"value\":\"...\"} | {\"action\":\"scroll\"} | ");
        sb.append("{\"action\":\"back\"} | {\"action\":\"done\"} | {\"action\":\"give_up\",\"why\":\"...\"}\n");
        sb.append("Rules: only use view ids or text that appear in the tree. ");
        sb.append("If two rows could be the target, or the goal is unclear, reply give_up. ");
        sb.append("Never invent ids. Never send, pay or delete.\n");
        sb.append("Goal: ").append(goal).append('\n');
        sb.append("Turn: ").append(turn + 1).append(" of ").append(maxActions).append('\n');
        sb.append("Tree:\n").append(t == null ? "(no screen)" : t.promptText()).append('\n');
        return sb.toString();
    }

    /** Prompt for the guard compiler: constrained JSON only (blueprint 3.3B). */
    public static String buildPatchPrompt(FailureRecord f, PruneResult t, String fixText, SkillDoc skill) {
        StringBuilder sb = new StringBuilder();
        sb.append("You write one small JSON guard patch for an Android skill file. Output JSON only.\n");
        sb.append("Schema: {\"target_step_id\":string,\"phase\":\"pre\"|\"post\",\"when_condition\":string,");
        sb.append("\"when_value\":string|null,\"why_summary\":string,\"fix_actions\":[{\"action\":string,\"text\":string|null}],");
        sb.append("\"verify_condition\":string}\n");
        sb.append("Allowed conditions: ime_covers_target, node_visible_above_ime, node_visible, view_id_present, ");
        sb.append("text_present, dialog_text_present, dialog_dismissed, keyboard_hidden, app_in_foreground\n");
        sb.append("Allowed actions: tap, tap_text, type, launch_app, hide_keyboard, retry_step, wait_for_node, scroll, back, dismiss_dialog\n");
        sb.append("Always end fix_actions with retry_step.\n");
        sb.append("Failure: ").append(f.kind).append(" on step ").append(f.stepId).append(" - ").append(f.message).append('\n');
        if (f.dialogText != null) sb.append("Dialog text: ").append(f.dialogText).append('\n');
        sb.append("User's fix, in their words: ").append(fixText).append('\n');
        sb.append("Steps: ");
        List<Map<String, Object>> steps = skill.steps();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(Y.str(steps.get(i), "id", "?")).append(':').append(Y.str(steps.get(i), "action", "?"));
        }
        sb.append('\n');
        sb.append("Tree at failure:\n").append(t == null ? "(none)" : t.promptText()).append('\n');
        return sb.toString();
    }
}
