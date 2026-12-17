package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The bounded slow path: at most five actions for a guard, up to eighteen for learning an unseen
 * job, one JSON action per model turn, and it stops on ambiguity, on a loop, or on anything that
 * looks like payment instead of tapping something plausible.
 */
public final class SlowPathAgent {
    public static final int MAX_ACTIONS = 5;
    /** A job being learned walks further than a guard being compiled: a flow is not five taps. */
    public static final int MAX_LEARN_ACTIONS = 18;

    public static final class Result {
        public boolean ok;
        public int actions;
        public FailureRecord failure;
        public String transcript = "";
        /** True when the model said the job was finished rather than running out of moves. */
        public boolean reachedGoal;
        /** True when the walk ended at a payment / sensitive screen or action, before touching it. */
        public boolean blockedBySafety;
        /** What the planner wants a person to answer (login, CAPTCHA, OTP, ambiguity). */
        public String askUser = "";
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
        List<String> history = new ArrayList<String>();
        Map<String, Integer> seen = new HashMap<String, Integer>();
        for (int i = 0; i < maxActions; i++) {
            PruneResult t = ui.snapshot();

            // Hard stop before the model is even asked: a payment or checkout screen ends the walk.
            String pay = SafetyGate.paymentScreenSignal(t);
            if (pay != null) {
                r.blockedBySafety = true;
                r.failure = new FailureRecord(FailureRecord.SAFETY_BLOCKED, "",
                        SafetyGate.BLOCK_HEADLINE + " (payment screen reached: \"" + pay + "\")");
                r.transcript = log.toString();
                return r;
            }

            String prompt = buildPrompt(goal, t, i, maxActions, history);
            String reply;
            try {
                reply = engine.complete(prompt, 512);
            } catch (Exception e) {
                r.failure = new FailureRecord(FailureRecord.NO_ENGINE, "", "engine error: " + e.getMessage());
                return r;
            }
            log.append("turn ").append(i + 1).append(": ").append(reply == null ? "" : reply.trim()).append('\n');
            if (l != null) l.trace("slow " + (i + 1) + " -> " + (reply == null ? "" : reply.trim()));
            Map<String, Object> action = Json.parseObjectLoose(reply);
            if (action == null) {
                r.failure = new FailureRecord(FailureRecord.UNKNOWN, "", "model did not return a JSON action");
                r.transcript = log.toString();
                return r;
            }
            String name = Y.str(action, "action", "").trim().toLowerCase();
            if ("done".equals(name)) {
                r.ok = true;
                r.reachedGoal = true;
                r.failure = null;
                r.transcript = log.toString();
                return r;
            }
            if ("give_up".equals(name) || name.isEmpty()) {
                r.failure = new FailureRecord(FailureRecord.UNKNOWN, "", "model stopped: " + Y.str(action, "why", name));
                r.transcript = log.toString();
                return r;
            }
            if ("ask_user".equals(name)) {
                String why = Y.str(action, "why", Y.str(action, "question", "the planner needs a person for this step"));
                r.askUser = why;
                r.failure = new FailureRecord(FailureRecord.ASK_USER, "", why);
                r.transcript = log.toString();
                return r;
            }
            ActionSpec a = toActionSpec(action, t);
            String key = treeKey(t) + "|" + a.action + "|" + a.describe();
            Integer times = seen.get(key);
            if (times != null && times.intValue() >= 2) {
                r.askUser = "the screen did not change after repeating the same step, so I stopped";
                r.failure = new FailureRecord(FailureRecord.LOOP_DETECTED, "", r.askUser);
                r.transcript = log.toString();
                return r;
            }
            seen.put(key, Integer.valueOf(times == null ? 1 : times.intValue() + 1));

            // Written down before it runs, from the screen it was chosen against.
            RecordedStep rs = capture(a, t);
            if (ActionSpec.READ.equals(a.action)) {
                rs.slot = slotOf(a.value);
            }
            Interpreter.Outcome o = interpreter.executeSingle(a, skill, slots, ui, l);
            if (!o.ok) {
                if (o.failure != null && (FailureRecord.CONFIRM_DENIED.equals(o.failure.kind)
                        || FailureRecord.SAFETY_BLOCKED.equals(o.failure.kind))) {
                    r.blockedBySafety = true;
                }
                r.failure = o.failure;
                r.transcript = log.toString();
                return r;
            }
            r.actions++;
            history.add((r.actions) + ". " + a.action + " " + shortTarget(a) + " -> ok");
            if (rs.usable()) r.recorded.add(rs);
        }
        r.failure = new FailureRecord(FailureRecord.UNKNOWN, "", "hit the " + maxActions + " action bound without finishing");
        r.transcript = log.toString();
        return r;
    }

    static String slotOf(String value) {
        if (value == null) return "value";
        String s = value.trim();
        if (s.startsWith("{{")) s = s.substring(2);
        if (s.endsWith("}}")) s = s.substring(0, s.length() - 2);
        if (s.startsWith("slots.")) s = s.substring(6);
        return s.isEmpty() ? "value" : s;
    }

    static String shortTarget(ActionSpec a) {
        if (a == null) return "";
        if (a.text != null && !a.text.isEmpty()) return "\"" + a.text + "\"";
        if (a.value != null && !a.value.isEmpty()) return a.value;
        if (!a.selector.isEmpty()) return a.selector.describe();
        if (a.pkg != null) return a.pkg;
        return "";
    }

    static String treeKey(PruneResult t) {
        if (t == null) return "";
        StringBuilder sb = new StringBuilder(t.pkg);
        for (PrunedNode n : t.nodes) sb.append('|').append(n.label()).append(n.simpleViewId());
        return Integer.toHexString(sb.toString().hashCode());
    }

    static ActionSpec toActionSpec(Map<String, Object> m) {
        return toActionSpec(m, null);
    }

    static ActionSpec toActionSpec(Map<String, Object> m, PruneResult t) {
        ActionSpec a = new ActionSpec();
        String name = Y.str(m, "action", "").trim().toLowerCase();
        if ("extract".equals(name)) name = ActionSpec.READ;
        if ("scroll_to_find".equals(name)) name = ActionSpec.SCROLL_UNTIL;
        if ("tap_text".equals(name)) name = ActionSpec.TAP_TEXT;
        if ("dismiss_dialog".equals(name)) name = ActionSpec.DISMISS_DIALOG;
        if ("hide_keyboard".equals(name)) name = ActionSpec.HIDE_KEYBOARD;
        if ("launch_app".equals(name)) name = ActionSpec.LAUNCH_APP;
        if ("open_url".equals(name)) name = ActionSpec.OPEN_URL;
        if ("scroll_until".equals(name)) name = ActionSpec.SCROLL_UNTIL;
        a.action = name;
        String viewId = Y.str(m, "view_id", Y.str(m, "id", null));
        String text = Y.str(m, "text", null);
        // A 4B model sometimes puts the visible words in the view_id field ("Wi-Fi"). A real
        // resource id always has the package:id/name shape, so anything else is treated as text.
        if (viewId != null && !viewId.contains(":") && !viewId.contains("/") && !viewId.trim().isEmpty()) {
            if (text == null) text = viewId.trim();
            viewId = null;
        }
        String desc = Y.str(m, "desc", Y.str(m, "content_desc", null));
        String hint = Y.str(m, "hint", null);
        String index = Y.str(m, "index", null);
        if (index != null && t != null) {
            try {
                PrunedNode n = t.byIdx(Integer.parseInt(index.trim()));
                if (n != null) {
                    if (n.text != null && !n.text.trim().isEmpty()) text = n.text.trim();
                    else if (n.desc != null && !n.desc.trim().isEmpty()) desc = n.desc.trim();
                    else if (n.hint != null && !n.hint.trim().isEmpty()) hint = n.hint.trim();
                    else if (!n.viewId.isEmpty()) viewId = n.viewId;
                }
            } catch (NumberFormatException ignored) {
                // not a number; fall through to the other selector fields
            }
        }
        if (viewId != null) a.selector = Selector.byViewId(viewId);
        else if (desc != null) a.selector = Selector.byDesc(desc);
        else if (text != null) a.selector = Selector.byText(text);
        else if (hint != null) a.selector = Selector.byHint(hint);
        a.text = text;
        a.timeoutMs = Y.i(m, "timeout_ms", 2500);
        if (ActionSpec.LAUNCH_APP.equals(name)) {
            a.pkg = Y.str(m, "package", Y.str(m, "app", Y.str(m, "app_name", Y.str(m, "value", null))));
            a.selector = new Selector();
            a.text = null;
        } else if (ActionSpec.OPEN_URL.equals(name)) {
            a.value = Y.str(m, "url", Y.str(m, "value", null));
            a.selector = new Selector();
        } else if (ActionSpec.READ.equals(name)) {
            String slot = slotOf(Y.str(m, "save_as", Y.str(m, "slot", Y.str(m, "var", "value"))));
            a.value = "{{" + slot + "}}";
        } else {
            a.value = Y.str(m, "value", null);
        }
        if (ActionSpec.SCROLL.equals(name)) {
            String dir = Y.str(m, "direction", "down").toLowerCase();
            a.forward = !("up".equals(dir) || "back".equals(dir) || "backward".equals(dir));
        }
        if (ActionSpec.SCROLL_UNTIL.equals(name)) {
            a.tries = Y.i(m, "tries", 4);
        }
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
        if (ActionSpec.LAUNCH_APP.equals(a.action)) {
            r.pkg = a.pkg;
            return r;
        }
        if (ActionSpec.OPEN_URL.equals(a.action)) {
            r.value = a.value;
            return r;
        }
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
            // Keep the resource id when there was no label at all, or when the same label appears
            // on more than one row (display and key both saying "7"): on replay the id binds the
            // exact control and the label is still the fallback on another build.
            boolean ambiguousLabel = !node.label().isEmpty() && labelCount(t, node.label()) > 1;
            if (r.text == null && r.desc == null && r.hint == null) r.viewId = blankToNull(node.viewId);
            else if (ambiguousLabel) r.viewId = blankToNull(node.viewId);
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

    static int labelCount(PruneResult t, String label) {
        if (t == null || label == null) return 0;
        int n = 0;
        for (PrunedNode p : t.nodes) if (label.equalsIgnoreCase(p.label())) n++;
        return n;
    }

    public static String buildPrompt(String goal, PruneResult t, int turn) {
        return buildPrompt(goal, t, turn, MAX_ACTIONS, null);
    }

    public static String buildPrompt(String goal, PruneResult t, int turn, int maxActions) {
        return buildPrompt(goal, t, turn, maxActions, null);
    }

    public static String buildPrompt(String goal, PruneResult t, int turn, int maxActions, List<String> history) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are the planner inside an Android automation agent. ");
        sb.append("You see one pruned screen tree. Reply with exactly one JSON object, no prose.\n");
        sb.append("Allowed actions:\n");
        sb.append("{\"action\":\"tap\",\"index\":3} or {\"action\":\"tap\",\"text\":\"Search buses\"} or {\"action\":\"tap\",\"view_id\":\"...\"} or {\"action\":\"tap\",\"desc\":\"...\"}\n");
        sb.append("{\"action\":\"type\",\"index\":4,\"value\":\"Pune\"} (or use text/view_id instead of index)\n");
        sb.append("{\"action\":\"launch_app\",\"app\":\"Calculator\"} (any installed app name, e.g. Chrome, Settings, Clock, Calculator)\n");
        sb.append("{\"action\":\"open_url\",\"url\":\"https://www.redbus.in\"}\n");
        sb.append("{\"action\":\"scroll\",\"direction\":\"down\"} or {\"action\":\"scroll_to_find\",\"text\":\"...\"}\n");
        sb.append("{\"action\":\"back\"} | {\"action\":\"home\"} | {\"action\":\"hide_keyboard\"} | {\"action\":\"wait\"}\n");
        sb.append("{\"action\":\"extract\",\"index\":3,\"save_as\":\"result\"} (saves that row's words for a later step)\n");
        sb.append("{\"action\":\"ask_user\",\"why\":\"...\"} | {\"action\":\"done\"} | {\"action\":\"give_up\",\"why\":\"...\"}\n");
        sb.append("Rules: only use indices, view ids or text that appear in the tree. ");
        sb.append("If two rows could be the target, or the goal is unclear, reply ask_user. ");
        sb.append("If the screen asks for login, OTP, CAPTCHA, Card/UPI details or payment, reply done (if the goal is reached) or ask_user. ");
        sb.append("Reduce the number of steps: tap a search box, type, then tap search. ");
        sb.append("Never tap Pay, Proceed to Pay, UPI, Card, Netbanking, Confirm Booking, Place Order or Book Now. Never invent ids.\n");
        sb.append("Goal: ").append(goal).append('\n');
        sb.append("Start now with the first action JSON.\n");
        sb.append("If the goal is a booking or search that lives on a website and no app is open for it, start with open_url to that site (for bus tickets use https://www.redbus.in).\n");
        sb.append("Reply done only when the whole goal is achieved (for a booking: only when the payment or checkout page is showing). Opening the app or website is just the first step, not done.\n");
        sb.append("Turn: ").append(turn + 1).append(" of ").append(maxActions).append('\n');
        if (history != null && !history.isEmpty()) {
            sb.append("Steps already done on this job (do not repeat them):\n");
            for (String h : history) sb.append(h).append('\n');
        }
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
        sb.append("text_present, text_absent, dialog_text_present, dialog_dismissed, keyboard_hidden, app_in_foreground\n");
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
