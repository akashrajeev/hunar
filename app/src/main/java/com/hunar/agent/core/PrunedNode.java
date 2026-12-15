package com.hunar.agent.core;

/** One compact, addressable row of the pruned UI tree. */
public final class PrunedNode {
    public int idx;
    public String role = "TXT";
    public String viewId = "";
    public String text = "";
    public String hint = "";
    public String desc = "";
    public int x1, y1, x2, y2;
    public boolean occluded;
    public boolean clickable;
    public boolean editable;
    public boolean scrollable;
    public boolean enabled = true;
    public boolean dialog;
    public Object tag;

    public int cx() { return (x1 + x2) / 2; }

    public int cy() { return (y1 + y2) / 2; }

    public String simpleViewId() {
        int slash = viewId.indexOf('/');
        return slash >= 0 ? viewId.substring(slash + 1) : viewId;
    }

    public String label() {
        if (text != null && !text.trim().isEmpty()) return text.trim();
        if (desc != null && !desc.trim().isEmpty()) return desc.trim();
        if (hint != null && !hint.trim().isEmpty()) return hint.trim();
        return "";
    }

    /** One line in the format the blueprint specifies for the model prompt. */
    public String line() {
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(idx).append("] ").append(role);
        if (!viewId.isEmpty()) sb.append(" id=").append(simpleViewId());
        if (!hint.isEmpty()) sb.append(" hint=\"").append(oneLine(hint)).append('"');
        if (!text.isEmpty()) sb.append(" text=\"").append(oneLine(text)).append('"');
        if (!desc.isEmpty() && !desc.equals(text)) sb.append(" desc=\"").append(oneLine(desc)).append('"');
        sb.append(" (").append(x1).append(',').append(y1).append(',').append(x2).append(',').append(y2).append(')');
        if (occluded) sb.append(" [OCCLUDED_BY_IME]");
        if (dialog) sb.append(" [DIALOG]");
        if (!enabled) sb.append(" [DISABLED]");
        return sb.toString();
    }

    static String oneLine(String s) {
        String t = s.replace('\n', ' ').replace('\r', ' ').replace('"', '\'');
        if (t.length() > 80) t = t.substring(0, 77) + "...";
        return t.trim();
    }
}
