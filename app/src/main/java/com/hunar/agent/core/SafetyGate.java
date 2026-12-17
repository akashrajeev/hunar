package com.hunar.agent.core;

import java.util.Map;

/** Hard gate: nothing that sends, pays, books or deletes runs without an explicit yes from the user. */
public final class SafetyGate {
    public static final String BLOCK_HEADLINE = "PAYMENT / SENSITIVE ACTION BLOCKED \u2014 Hunar stopped safely here";

    private static final String[] DESTRUCTIVE = {
            "send", "pay", "pay now", "proceed to pay", "proceed to payment", "make payment",
            "confirm payment", "payment", "checkout", "upi", "add card", "debit card",
            "credit card", "card number", "cvv", "netbanking", "net banking", "otp",
            "enter otp", "verify otp", "delete", "buy", "order", "place order", "book now",
            "confirm booking", "complete booking", "transfer", "call",
            "post", "publish", "share", "submit", "uninstall", "wallet"
    };

    /** Words that mark a screen as the payment / checkout step, wherever they appear. */
    private static final String[] PAYMENT_SCREEN = {
            "proceed to pay", "pay now", "make payment", "confirm payment", "payment options",
            "payment method", "select payment", "upi", "credit card", "debit card", "netbanking",
            "net banking", "cvv", "enter otp", "verify otp", "checkout", "complete payment",
            "pay securely", "confirm booking", "place order", "booking confirmed", "pay & confirm"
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
        return BLOCK_HEADLINE + ". Confirm before this runs: " + a.describe();
    }

    /**
     * Returns the first payment/checkout signal on this screen, or null when it is an ordinary screen.
     * The slow path checks this before every model turn, so a planner can never tap into a payment.
     */
    public static String paymentScreenSignal(PruneResult t) {
        if (t == null) return null;
        StringBuilder all = new StringBuilder();
        for (PrunedNode n : t.nodes) {
            if (n.label() != null) all.append(' ').append(n.label().toLowerCase());
            if (n.desc != null) all.append(' ').append(n.desc.toLowerCase());
            if (n.hint != null) all.append(' ').append(n.hint.toLowerCase());
        }
        String hay = all.toString();
        for (String w : PAYMENT_SCREEN) if (hay.contains(w)) return w;
        if (hay.contains("pay") && (hay.contains("total") || hay.contains("amount") || hay.contains("fare"))) return "pay";
        return null;
    }

    public static boolean isPaymentScreen(PruneResult t) {
        return paymentScreenSignal(t) != null;
    }

    public static boolean needsConfirm(Map<String, Object> step) {
        return needsConfirm(ActionSpec.from(step));
    }
}
