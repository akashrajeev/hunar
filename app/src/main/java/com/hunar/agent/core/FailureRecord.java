package com.hunar.agent.core;

import java.util.Map;

/** What the slow path hands to the guard compiler when it stops. */
public final class FailureRecord {
    public static final String IME_OCCLUSION = "IME_OCCLUSION";
    public static final String DIALOG_BLOCKING = "DIALOG_BLOCKING";
    public static final String TARGET_NOT_FOUND = "TARGET_NOT_FOUND";
    public static final String AMBIGUOUS_MATCH = "AMBIGUOUS_MATCH";
    public static final String VERIFY_FAILED = "VERIFY_FAILED";
    public static final String CONFIRM_DENIED = "CONFIRM_DENIED";
    public static final String APP_NOT_FOREGROUND = "APP_NOT_FOREGROUND";
    public static final String COMPLETION_FAILED = "COMPLETION_FAILED";
    public static final String NO_ENGINE = "NO_ENGINE";
    public static final String UNKNOWN = "UNKNOWN";
    /** The planner reached a wall it should not cross alone: login, CAPTCHA, OTP, ambiguity. */
    public static final String ASK_USER = "ASK_USER";
    /** The same action on the same screen repeated; stop instead of looping. */
    public static final String LOOP_DETECTED = "LOOP_DETECTED";
    /** A payment / checkout / sensitive screen or action: stopped before anything was confirmed. */
    public static final String SAFETY_BLOCKED = "SAFETY_BLOCKED";

    public String kind = UNKNOWN;
    public String stepId = "";
    public String message = "";
    public String dialogText;
    public String targetViewId;
    public int occludedNodeIdx = -1;
    public String treeSnapshot = "";
    public long ts = System.currentTimeMillis();

    public FailureRecord() {}

    public FailureRecord(String kind, String stepId, String message) {
        this.kind = kind;
        this.stepId = stepId;
        this.message = message;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = Y.map();
        m.put("kind", kind);
        m.put("step_id", stepId);
        m.put("message", message);
        if (dialogText != null) m.put("dialog_text", dialogText);
        if (targetViewId != null) m.put("target_view_id", targetViewId);
        if (occludedNodeIdx >= 0) m.put("occluded_node", Integer.valueOf(occludedNodeIdx));
        m.put("ts", Long.valueOf(ts));
        return m;
    }

    public String headline() {
        if (IME_OCCLUSION.equals(kind)) return "Paused: soft keyboard covers the target field";
        if (DIALOG_BLOCKING.equals(kind)) return "Paused: " + (dialogText != null ? "\"" + dialogText + "\" dialog" : "a dialog") + " is in the way";
        if (TARGET_NOT_FOUND.equals(kind)) return "Paused: target not on screen";
        if (AMBIGUOUS_MATCH.equals(kind)) return "Paused: more than one match, not guessing";
        if (VERIFY_FAILED.equals(kind)) return "Paused: check after the step did not pass";
        if (CONFIRM_DENIED.equals(kind)) return "Stopped: you declined the confirmation";
        if (NO_ENGINE.equals(kind)) return "Stopped: no inference engine loaded";
        if (ASK_USER.equals(kind)) return "Paused: I need you for this step";
        if (LOOP_DETECTED.equals(kind)) return "Paused: I was about to repeat the same step, so I stopped";
        if (SAFETY_BLOCKED.equals(kind)) return "PAYMENT / SENSITIVE ACTION BLOCKED \u2014 Hunar stopped safely here";
        return "Paused: " + (message == null || message.isEmpty() ? kind : message);
    }
}
