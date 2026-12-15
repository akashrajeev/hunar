package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;

/** A plain snapshot of one view, so all tree logic stays testable off-device. */
public final class Node {
    public String pkg = "";
    public String cls = "";
    public String viewId = "";
    public String text = "";
    public String hint = "";
    public String desc = "";
    public boolean clickable;
    public boolean longClickable;
    public boolean editable;
    public boolean scrollable;
    public boolean checkable;
    public boolean checked;
    public boolean enabled = true;
    public boolean visible = true;
    public boolean focused;
    public int x1, y1, x2, y2;
    public boolean dialogWindow;
    public Object tag;
    public final List<Node> children = new ArrayList<Node>();

    public int cx() { return (x1 + x2) / 2; }

    public int cy() { return (y1 + y2) / 2; }

    public int width() { return Math.max(0, x2 - x1); }

    public int height() { return Math.max(0, y2 - y1); }

    public String label() {
        if (text != null && !text.trim().isEmpty()) return text.trim();
        if (desc != null && !desc.trim().isEmpty()) return desc.trim();
        if (hint != null && !hint.trim().isEmpty()) return hint.trim();
        return "";
    }

    public String simpleViewId() {
        if (viewId == null) return "";
        int slash = viewId.indexOf('/');
        return slash >= 0 ? viewId.substring(slash + 1) : viewId;
    }
}
