package com.hunar.agent.core;

import java.util.Map;

/** Hard gate: nothing that sends, pays or deletes runs without an explicit yes from the user. */
public final class SafetyGate {
    private static final String[] DESTRUCTIVE = {
            "send", "pay", "pay now", "delete", "buy", "order", "place order", "transfer", "call",
            "post", "publish", "share", "submit", "confirm payment", "checkout", "uninstall"
    };

    private SafetyGate() {}

    public static boolean needsConfirm(ActionSpec a) {
        if (a == null) return false;
        if (a.requiresConfirm) return true;
        String act = a.action == null ? "" : a.action;
        if (ActionSpec.SEND.equals(act) || ActionSpec.PAY.equals(act) || ActionSpec.DELETE.equals(act)) return true;
        String hay = ((a.text == null ? "" : a.text) + " " + (a.value == null ? "" : a.value) + " " + a.selector.labelHint()).toLowerCase();
        for (String w : DESTRUCTIVE) if (hay.contains(w)) return true;
        return false;
    }

    public static String prompt(ActionSpec a) {
        return "Confirm before this runs: " + a.describe();
    }

    public static boolean needsConfirm(Map<String, Object> step) {
        return needsConfirm(ActionSpec.from(step));
    }
}
