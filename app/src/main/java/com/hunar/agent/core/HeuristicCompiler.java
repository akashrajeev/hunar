package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Compiles a plain-language correction into a guard patch without a model.
 * This is the deterministic fallback path: it reads the words the user actually used and the
 * failure the runner recorded. When it cannot map the words, it says so instead of inventing.
 */
public final class HeuristicCompiler {
    private HeuristicCompiler() {}

    public static GuardPatch compile(String fixText, FailureRecord f, SkillDoc skill) {
        GuardPatch p = new GuardPatch();
        p.failureKind = f == null ? FailureRecord.UNKNOWN : f.kind;
        p.source = "rule";
        String fix = fixText == null ? "" : fixText.toLowerCase();
        String stepId = f == null ? "" : f.stepId;
        p.targetStepId = stepId;
        String viewId = stepViewId(skill, stepId);
        String quoted = quotedTarget(fixText);
        String dialogText = f != null && f.dialogText != null ? f.dialogText : quoted;

        boolean wantsKeyboard = contains(fix, "keyboard", "hide the keys", "ime", "dismiss the keys");
        boolean wantsDialog = contains(fix, "popup", "pop-up", "dialog", "modal", "not now", "dismiss", "close it", "skip", "banner");
        boolean wantsScroll = contains(fix, "scroll");
        boolean wantsWait = contains(fix, "wait", "slow", "give it a second", "load");
        boolean wantsBack = contains(fix, "go back", "press back", "back first", "back out", "navigate back",
                "hit back", "tap back", "screen is wrong", "start screen", "previous screen");

        if (wantsKeyboard || (f != null && FailureRecord.IME_OCCLUSION.equals(f.kind))) {
            p.phase = "pre";
            p.whenCondition = Conditions.IME_COVERS_TARGET;
            p.whenSelectorViewId = viewId;
            add(p.fixActions, Y.map("action", ActionSpec.HIDE_KEYBOARD));
            add(p.fixActions, Y.map("action", ActionSpec.RETRY_STEP));
            p.verifyCondition = Conditions.NODE_VISIBLE_ABOVE_IME;
            p.verifySelectorViewId = viewId;
            p.whySummary = "failed once: soft keyboard covered " + shortId(viewId) + "; hiding it before typing";
            return p;
        }
        if (wantsDialog || (f != null && FailureRecord.DIALOG_BLOCKING.equals(f.kind))) {
            String target = quoted != null ? quoted : (dialogText != null ? dialogText : "Not now");
            p.phase = "pre";
            p.whenCondition = Conditions.DIALOG_TEXT_PRESENT;
            p.whenValue = dialogText;
            add(p.fixActions, Y.map("action", ActionSpec.TAP_TEXT, "text", target));
            add(p.fixActions, Y.map("action", ActionSpec.RETRY_STEP));
            p.verifyCondition = Conditions.DIALOG_DISMISSED;
            p.verifySelectorViewId = viewId;
            p.whySummary = "failed once: \"" + target + "\" was in the way; tapping it before the step";
            return p;
        }
        if (wantsScroll) {
            p.phase = "pre";
            p.whenCondition = Conditions.NODE_VISIBLE;
            p.whenSelectorViewId = viewId;
            add(p.fixActions, Y.map("action", ActionSpec.SCROLL, "direction", "forward"));
            add(p.fixActions, Y.map("action", ActionSpec.RETRY_STEP));
            p.verifyCondition = Conditions.NODE_VISIBLE;
            p.verifySelectorViewId = viewId;
            p.whySummary = "failed once: target was below the fold; scrolling before the step";
            return p;
        }
        if (wantsWait) {
            p.phase = "pre";
            p.whenCondition = Conditions.APP_IN_FOREGROUND;
            p.whenValue = skill == null ? null : skill.targetPkg();
            Map<String, Object> wait = Y.map("action", ActionSpec.WAIT_FOR_NODE, "timeout_ms", Integer.valueOf(2500));
            if (viewId != null) wait.put("selector", Y.map("view_id", viewId));
            add(p.fixActions, wait);
            add(p.fixActions, Y.map("action", ActionSpec.RETRY_STEP));
            p.verifyCondition = Conditions.NODE_VISIBLE;
            p.verifySelectorViewId = viewId;
            p.whySummary = "failed once: screen was not ready; waiting for the field before the step";
            return p;
        }
        if (wantsBack) {
            // The app was left on a sub-screen. Guard: while the start page's text is missing, press
            // Back (verified by that text appearing) and re-attempt the step.
            String startText = stepWaitText(skill, stepId);
            if (startText == null) startText = quoted;
            if (startText != null) {
                p.phase = "pre";
                p.whenCondition = Conditions.TEXT_ABSENT;
                p.whenValue = startText;
                add(p.fixActions, Y.map("action", ActionSpec.BACK_UNTIL, "value", startText, "tries", Integer.valueOf(4)));
                add(p.fixActions, Y.map("action", ActionSpec.RETRY_STEP));
                p.verifyCondition = Conditions.TEXT_PRESENT;
                p.verifyValue = startText;
                p.whySummary = "failed once: the screen was not the starting page; pressing back until \"" + startText + "\" is showing";
                return p;
            }
        }
        if (quoted != null) {
            p.phase = "pre";
            p.whenCondition = Conditions.TEXT_PRESENT;
            p.whenValue = quoted;
            add(p.fixActions, Y.map("action", ActionSpec.TAP_TEXT, "text", quoted));
            add(p.fixActions, Y.map("action", ActionSpec.RETRY_STEP));
            p.verifyCondition = Conditions.NODE_VISIBLE;
            p.verifySelectorViewId = viewId;
            p.whySummary = "failed once: tapped \"" + quoted + "\" first, as instructed";
            return p;
        }
        p.phase = "pre";
        p.whenCondition = Conditions.NODE_VISIBLE;
        p.whenSelectorViewId = viewId;
        add(p.fixActions, Y.map("action", ActionSpec.WAIT_FOR_NODE, "timeout_ms", Integer.valueOf(2500)));
        add(p.fixActions, Y.map("action", ActionSpec.RETRY_STEP));
        p.verifyCondition = Conditions.NODE_VISIBLE;
        p.verifySelectorViewId = viewId;
        p.source = "rule-default";
        p.whySummary = "no specific fix recognised in \"" + trimTo(fixText, 60) + "\"; re-reading the screen and retrying once";
        return p;
    }

    static void add(List<Map<String, Object>> list, Map<String, Object> item) { list.add(item); }

    static boolean contains(String hay, String... needles) {
        for (String n : needles) if (hay.contains(n)) return true;
        return false;
    }

    /** Text in quotes, e.g. 'tap "Not now"' -> Not now. */
    public static String quotedTarget(String fixText) {
        if (fixText == null) return null;
        char[] quotes = {'"', '\u201c', '\u2018', '\''};
        for (char q : quotes) {
            int a = fixText.indexOf(q);
            if (a < 0) continue;
            int b = fixText.indexOf(q == '\u201c' ? '\u201d' : (q == '\u2018' ? '\u2019' : q), a + 1);
            if (b > a + 1) return fixText.substring(a + 1, b).trim();
        }
        return null;
    }

    /** The words a step waits to see (text_present value), or null when it does not wait for text. */
    static String stepWaitText(SkillDoc skill, String stepId) {
        if (skill == null || stepId == null) return null;
        Map<String, Object> step = skill.stepById(stepId);
        if (step == null) return null;
        Map<String, Object> wf = Y.map(step, "wait_for");
        if (Conditions.TEXT_PRESENT.equals(Y.str(wf, "condition", ""))) {
            String v = Y.str(wf, "value", null);
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return null;
    }

    static String stepViewId(SkillDoc skill, String stepId) {
        if (skill == null || stepId == null) return null;
        Map<String, Object> step = skill.stepById(stepId);
        if (step == null) return null;
        Selector s = Selector.from(Y.map(step, "selector"));
        if (s.viewId != null) return s.viewId;
        Selector wf = Selector.from(Y.map(Y.map(step, "wait_for"), "selector"));
        return wf.viewId;
    }

    static String shortId(String viewId) {
        if (viewId == null) return "the field";
        int slash = viewId.indexOf('/');
        return slash >= 0 ? viewId.substring(slash + 1) : viewId;
    }

    static String trimTo(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n - 1) + "\u2026";
    }
}
