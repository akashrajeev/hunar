package com.hunar.agent.core;

/** Every condition the runner can check against one screen read. Unknown names fail closed. */
public final class Conditions {
    public static final String IME_COVERS_TARGET = "ime_covers_target";
    public static final String NODE_VISIBLE_ABOVE_IME = "node_visible_above_ime";
    public static final String NODE_VISIBLE = "node_visible";
    public static final String VIEW_ID_PRESENT = "view_id_present";
    public static final String TEXT_PRESENT = "text_present";
    /** No row on screen has words containing this value: the app is not on the page a step expects. */
    public static final String TEXT_ABSENT = "text_absent";
    public static final String DIALOG_TEXT_PRESENT = "dialog_text_present";
    public static final String DIALOG_DISMISSED = "dialog_dismissed";
    public static final String KEYBOARD_HIDDEN = "keyboard_hidden";
    public static final String APP_IN_FOREGROUND = "app_in_foreground";
    /** The screen has stopped moving: no window event for a short quiet window. */
    public static final String IDLE = "idle";

    private Conditions() {}

    public static boolean known(String name) {
        return IME_COVERS_TARGET.equals(name) || NODE_VISIBLE_ABOVE_IME.equals(name) || NODE_VISIBLE.equals(name)
                || VIEW_ID_PRESENT.equals(name) || TEXT_PRESENT.equals(name) || TEXT_ABSENT.equals(name) || DIALOG_TEXT_PRESENT.equals(name)
                || DIALOG_DISMISSED.equals(name) || KEYBOARD_HIDDEN.equals(name) || APP_IN_FOREGROUND.equals(name)
                || IDLE.equals(name);
    }

    /**
     * A condition whose timeout is not a failure. Settling is best effort: if the screen keeps
     * moving we go on and say so, because the step itself already ran. Element conditions are not
     * advisory and still stop the run when they time out.
     */
    public static boolean advisory(String name) {
        return IDLE.equals(name);
    }

    public static boolean eval(Condition c, PruneResult t) {
        if (c == null || t == null) return false;
        String n = c.name == null ? "" : c.name;
        if (IME_COVERS_TARGET.equals(n)) {
            if (!t.imeOpen) return false;
            if (c.selector.isEmpty()) return true;
            for (PrunedNode p : c.selector.find(t)) if (p.occluded) return true;
            return false;
        }
        if (NODE_VISIBLE_ABOVE_IME.equals(n)) {
            if (c.selector.isEmpty()) return false;
            for (PrunedNode p : c.selector.find(t)) if (!p.occluded && p.enabled) return true;
            return false;
        }
        if (NODE_VISIBLE.equals(n)) return !c.selector.find(t).isEmpty();
        if (VIEW_ID_PRESENT.equals(n)) {
            String want = c.value != null ? c.value : c.selector.viewId;
            if (want == null) return false;
            for (PrunedNode p : t.nodes) {
                if (p.viewId != null && (p.viewId.equals(want) || p.simpleViewId().equals(Selector.simpleName(want)))) return true;
            }
            return false;
        }
        if (TEXT_PRESENT.equals(n)) {
            String want = c.value != null ? c.value : c.selector.text;
            return hasText(t, want);
        }
        if (TEXT_ABSENT.equals(n)) {
            String want = c.value != null ? c.value : c.selector.text;
            if (want == null) return false;
            for (PrunedNode p : t.nodes) if (p.label().toLowerCase().contains(want.toLowerCase())) return false;
            return true;
        }
        if (DIALOG_TEXT_PRESENT.equals(n)) {
            String want = c.value != null ? c.value : c.selector.text;
            for (PrunedNode p : t.nodes) {
                if (!p.dialog && !looksLikeDialog(p)) continue;
                if (want == null || p.label().toLowerCase().contains(want.toLowerCase())) return true;
            }
            return false;
        }
        if (DIALOG_DISMISSED.equals(n)) {
            String want = c.value != null ? c.value : c.selector.text;
            for (PrunedNode p : t.nodes) {
                if (!p.dialog && !looksLikeDialog(p)) continue;
                if (want == null || p.label().toLowerCase().contains(want.toLowerCase())) return false;
            }
            return true;
        }
        if (KEYBOARD_HIDDEN.equals(n)) return !t.imeOpen;
        if (APP_IN_FOREGROUND.equals(n)) {
            String want = c.value != null ? c.value : c.selector.text;
            return want != null && t.pkg != null && (t.pkg.equals(want) || t.pkg.startsWith(want));
        }
        if (IDLE.equals(n)) return t.settled;
        return false;
    }

    /** True when any row's words contain the given text (case-insensitive). */
    public static boolean hasText(PruneResult t, String want) {
        if (t == null || want == null) return false;
        for (PrunedNode p : t.nodes) if (p.label().toLowerCase().contains(want.toLowerCase())) return true;
        return false;
    }

    static boolean looksLikeDialog(PrunedNode p) {
        if (p.dialog) return true;
        String l = p.label().toLowerCase();
        return l.equals("not now") || l.equals("discard") || l.equals("allow") || l.equals("later")
                || l.equals("skip") || l.equals("cancel") || l.equals("ok") || l.equals("got it");
    }
}
