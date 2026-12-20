package com.hunar.agent.core;

/**
 * Turns a raw view tree into the small, addressable tree the runner and the model use.
 * Pure logic: no Android types, so it runs in the JVM harness.
 */
public final class UiTreePruner {
    public static final int MAX_NODES = 90;
    public static final int MAX_DEPTH = 60;

    public PruneResult prune(Node root, String pkg, int imeTopY, int rawNodeCount, long tookMs) {
        PruneResult out = new PruneResult();
        out.pkg = pkg == null ? "" : pkg;
        out.imeTopY = imeTopY;
        out.imeOpen = imeTopY > 0;
        out.rawNodeCount = rawNodeCount;
        out.tookMs = tookMs;
        out.rawCharCount = rawNodeCount * 62; // 62 chars is a conservative raw line cost per node
        if (root == null) return out;
        walk(root, out, 0);
        if (out.nodes.size() >= MAX_NODES) out.truncated = true;
        return out;
    }

    private void walk(Node n, PruneResult out, int depth) {
        if (n == null || out.nodes.size() >= MAX_NODES || depth > MAX_DEPTH) return;
        if (keep(n)) {
            PrunedNode p = new PrunedNode();
            p.role = role(n);
            p.viewId = n.viewId == null ? "" : n.viewId;
            p.text = trim(n.text);
            p.hint = trim(n.hint);
            p.desc = trim(n.desc);
            p.x1 = n.x1; p.y1 = n.y1; p.x2 = n.x2; p.y2 = n.y2;
            p.clickable = n.clickable;
            p.editable = n.editable;
            p.scrollable = n.scrollable;
            p.enabled = n.enabled;
            p.dialog = n.dialogWindow || (n.cls != null && n.cls.contains("Dialog"));
            p.tag = n.tag;
            if (out.imeOpen && n.y2 > out.imeTopY && (n.editable || n.clickable)) p.occluded = true;
            if (!duplicateOf(out, p)) {
                p.idx = out.nodes.size() + 1;
                out.nodes.add(p);
            }
        }
        for (Node c : n.children) walk(c, out, depth + 1);
    }

    /**
     * Some builds (Huawei Settings, for one) expose the same row twice at the same place and with
     * the same words. That is one control, not two, so a second identical copy is dropped before
     * the runner can call the screen ambiguous. Two genuinely different rows differ in bounds.
     */
    static boolean duplicateOf(PruneResult out, PrunedNode p) {
        for (PrunedNode e : out.nodes) {
            if (e.x1 == p.x1 && e.y1 == p.y1 && e.x2 == p.x2 && e.y2 == p.y2
                    && e.role.equals(p.role) && e.viewId.equals(p.viewId)
                    && e.text.equals(p.text) && e.hint.equals(p.hint) && e.desc.equals(p.desc)) {
                return true;
            }
        }
        return false;
    }

    /** Keeps only rows a human could point at or a runner could act on. */
    static boolean keep(Node n) {
        if (n == null || !n.visible) return false;
        if (n.x2 <= n.x1 || n.y2 <= n.y1) return false;
        boolean labelled = !trim(n.text).isEmpty() || !trim(n.hint).isEmpty() || !trim(n.desc).isEmpty();
        boolean actionable = n.clickable || n.editable || n.scrollable;
        boolean hasId = n.viewId != null && !n.viewId.isEmpty();
        return labelled || n.editable || (actionable && hasId) || (actionable && n.checkable);
    }

    static String role(Node n) {
        String cls = n.cls == null ? "" : n.cls.toLowerCase();
        if (n.editable) return "EDIT";
        if (n.checkable) return cls.contains("switch") || cls.contains("toggle") ? "SWITCH" : "CHK";
        if (n.scrollable) return "LIST";
        if (n.clickable) return "BTN";
        if (cls.contains("image")) return "IMG";
        if (cls.contains("edittext")) return "EDIT";
        return "TXT";
    }

    static String trim(String s) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').replace('\r', ' ').trim();
        return t;
    }
}
