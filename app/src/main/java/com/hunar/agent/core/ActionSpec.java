package com.hunar.agent.core;

import java.util.Map;

public final class ActionSpec {
    public static final String TAP = "tap";
    public static final String TAP_TEXT = "tap_text";
    public static final String TYPE = "type";
    public static final String LAUNCH_APP = "launch_app";
    public static final String HIDE_KEYBOARD = "hide_keyboard";
    public static final String RETRY_STEP = "retry_step";
    public static final String WAIT_FOR_NODE = "wait_for_node";
    public static final String SCROLL = "scroll";
    public static final String BACK = "back";
    public static final String DISMISS_DIALOG = "dismiss_dialog";
    public static final String SEND = "send";
    public static final String PAY = "pay";
    public static final String DELETE = "delete";
    /** Open a link, for the half of a job that lives in a browser or a payment page. */
    public static final String OPEN_URL = "open_url";
    /** Scroll until a named thing appears, instead of one blind scroll. */
    public static final String SCROLL_UNTIL = "scroll_until";
    /** Read what a row says into a slot, so a later step can compare or type it. */
    public static final String READ = "read";
    /** Go to the launcher home screen, so the next launch starts from a clean state. */
    public static final String HOME = "home";
    /** Event-driven pause: wait until the screen settles (or a named thing appears). */
    public static final String WAIT = "wait";
    /** Press Back until the named text appears (or tries run out): climbs out of sub-screens and IME. */
    public static final String BACK_UNTIL = "back_until";

    public String action = "";
    public Selector selector = new Selector();
    public String text;
    public String value;
    public String pkg;
    public int timeoutMs = 2000;
    /** How many screens to scroll through before giving up. */
    public int tries;
    public boolean forward = true;
    public boolean requiresConfirm;

    public static ActionSpec from(Map<String, Object> m) {
        ActionSpec a = new ActionSpec();
        if (m == null) return a;
        a.action = Y.str(m, "action", "");
        a.selector = Selector.from(Y.map(m, "selector"));
        a.text = Y.str(m, "text", null);
        a.value = Y.str(m, "value", null);
        a.pkg = Y.str(m, "package", null);
        a.timeoutMs = Y.i(m, "timeout_ms", 2000);
        a.tries = Y.i(m, "tries", 4);
        a.forward = !"back".equals(Y.str(m, "direction", "forward"));
        a.requiresConfirm = Y.b(m, "requires_confirm", false);
        return a;
    }

    public static boolean known(String action) {
        return TAP.equals(action) || TAP_TEXT.equals(action) || TYPE.equals(action) || LAUNCH_APP.equals(action)
                || HIDE_KEYBOARD.equals(action) || RETRY_STEP.equals(action) || WAIT_FOR_NODE.equals(action)
                || SCROLL.equals(action) || BACK.equals(action) || DISMISS_DIALOG.equals(action)
                || SEND.equals(action) || PAY.equals(action) || DELETE.equals(action)
                || OPEN_URL.equals(action) || SCROLL_UNTIL.equals(action) || READ.equals(action)
                || HOME.equals(action) || WAIT.equals(action) || BACK_UNTIL.equals(action);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = Y.map();
        m.put("action", action);
        if (!selector.isEmpty()) m.put("selector", selector.toMap());
        if (text != null) m.put("text", text);
        if (value != null) m.put("value", value);
        if (pkg != null) m.put("package", pkg);
        if (requiresConfirm) m.put("requires_confirm", Boolean.TRUE);
        return m;
    }

    public String describe() {
        StringBuilder sb = new StringBuilder(action);
        if (!selector.isEmpty()) sb.append(' ').append(selector.describe());
        if (text != null) sb.append(" \"").append(text).append('"');
        if (value != null) sb.append(" -> ").append(value);
        return sb.toString();
    }
}
