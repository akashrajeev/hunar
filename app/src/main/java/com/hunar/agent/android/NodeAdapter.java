package com.hunar.agent.android;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import com.hunar.agent.core.Node;

/** Copies a platform view tree into plain nodes. Depth and node caps keep a big app from stalling us. */
public final class NodeAdapter {
    public static final int MAX_NODES = 900;
    public static final int MAX_DEPTH = 40;

    private NodeAdapter() {}

    public static Node read(AccessibilityNodeInfo root, boolean dialogWindow, int[] outCount) {
        int[] count = new int[]{0};
        Node n = convert(root, 0, count, dialogWindow);
        if (outCount != null && outCount.length > 0) outCount[0] = count[0];
        return n;
    }

    static Node convert(AccessibilityNodeInfo in, int depth, int[] count, boolean dialogWindow) {
        if (in == null || depth > MAX_DEPTH || count[0] >= MAX_NODES) return null;
        count[0]++;
        Node out = new Node();
        out.tag = in;
        out.dialogWindow = dialogWindow;
        CharSequence cls = in.getClassName();
        out.cls = cls == null ? "" : cls.toString();
        CharSequence pkg = in.getPackageName();
        out.pkg = pkg == null ? "" : pkg.toString();
        out.viewId = in.getViewIdResourceName() == null ? "" : in.getViewIdResourceName();
        out.text = str(in.getText());
        out.desc = str(in.getContentDescription());
        out.hint = str(in.getHintText());
        Rect r = new Rect();
        in.getBoundsInScreen(r);
        out.x1 = r.left; out.y1 = r.top; out.x2 = r.right; out.y2 = r.bottom;
        out.clickable = in.isClickable();
        out.longClickable = in.isLongClickable();
        out.editable = in.isEditable();
        out.scrollable = in.isScrollable();
        out.checkable = in.isCheckable();
        out.checked = in.isChecked();
        out.enabled = in.isEnabled();
        out.visible = in.isVisibleToUser();
        out.focused = in.isFocused();
        int cc = in.getChildCount();
        for (int i = 0; i < cc; i++) {
            if (count[0] >= MAX_NODES) break;
            Node child = convert(in.getChild(i), depth + 1, count, dialogWindow);
            if (child != null) out.children.add(child);
        }
        return out;
    }

    static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }
}
