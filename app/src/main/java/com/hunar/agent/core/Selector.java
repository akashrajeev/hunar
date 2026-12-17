package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** How a skill names a thing on screen. view_id first, text as fallback, per the blueprint. */
public final class Selector {
    public String viewId;
    public String text;
    public String textFallback;
    public String desc;
    /** The words a field shows before anything is typed in it. Often the only label a form field has. */
    public String hint;
    public boolean aboveIme;

    public static Selector from(Map<String, Object> m) {
        Selector s = new Selector();
        if (m == null) return s;
        s.viewId = emptyToNull(Y.str(m, "view_id"));
        s.text = emptyToNull(Y.str(m, "text"));
        s.textFallback = emptyToNull(Y.str(m, "text_fallback"));
        s.desc = emptyToNull(Y.str(m, "desc"));
        s.hint = emptyToNull(Y.str(m, "hint"));
        s.aboveIme = Y.b(m, "above_ime", false);
        return s;
    }

    public static Selector byViewId(String id) {
        Selector s = new Selector();
        s.viewId = id;
        return s;
    }

    public static Selector byText(String text) {
        Selector s = new Selector();
        s.text = text;
        return s;
    }

    public static Selector byDesc(String desc) {
        Selector s = new Selector();
        s.desc = desc;
        return s;
    }

    public static Selector byHint(String hint) {
        Selector s = new Selector();
        s.hint = hint;
        return s;
    }

    public boolean isEmpty() {
        return viewId == null && text == null && textFallback == null && desc == null && hint == null;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = Y.map();
        if (viewId != null) m.put("view_id", viewId);
        if (text != null) m.put("text", text);
        if (textFallback != null) m.put("text_fallback", textFallback);
        if (desc != null) m.put("desc", desc);
        if (hint != null) m.put("hint", hint);
        if (aboveIme) m.put("above_ime", Boolean.TRUE);
        return m;
    }

    public boolean matches(PrunedNode n) {
        if (n == null) return false;
        if (aboveIme && n.occluded) return false;
        if (viewId != null) {
            String id = n.viewId;
            if (id == null || id.isEmpty()) return false;
            if (!id.equals(viewId) && !id.endsWith("/" + simpleName(viewId)) && !simpleName(id).equals(simpleName(viewId))) return false;
            if (text != null && !textMatches(n, text, false)) return textFallback != null && textMatches(n, textFallback, true);
            return true;
        }
        if (text != null && textMatches(n, text, false)) return true;
        if (textFallback != null && textMatches(n, textFallback, true)) return true;
        if (desc != null) {
            String d = n.desc == null ? "" : n.desc.toLowerCase();
            if (d.contains(desc.toLowerCase())) return true;
        }
        if (hint != null) {
            String h = n.hint == null ? "" : n.hint.trim().toLowerCase();
            if (h.equals(hint.trim().toLowerCase())) return true;
        }
        return false;
    }

    public List<PrunedNode> find(PruneResult t) {
        List<PrunedNode> out = new ArrayList<PrunedNode>();
        if (t == null || isEmpty()) return out;
        for (PrunedNode n : t.nodes) if (matches(n)) out.add(n);
        return out;
    }

    /** Picks one match, or null when the screen is ambiguous. Never guesses between peers. */
    public PrunedNode pick(PruneResult t) {
        List<PrunedNode> hits = find(t);
        if (hits.size() == 1) return hits.get(0);
        List<PrunedNode> usable = new ArrayList<PrunedNode>();
        for (PrunedNode n : hits) if (n.enabled && !n.occluded) usable.add(n);
        if (usable.size() == 1) return usable.get(0);
        if (usable.size() > 1) {
            // Several rows share the words; when exactly one is a real control (a calculator's
            // display vs its "1" key), pick the control. Two controls stay ambiguous.
            PrunedNode act = null;
            int count = 0;
            for (PrunedNode n : usable) if (n.clickable || n.editable) { act = n; count++; }
            if (count == 1) return act;
        }
        return null;
    }

    public int matchCount(PruneResult t) { return find(t).size(); }

    static boolean textMatches(PrunedNode n, String wanted, boolean contains) {
        String w = wanted.trim().toLowerCase();
        String label = n.label().toLowerCase();
        if (label.equals(w)) return true;
        if (contains && label.contains(w)) return true;
        if (n.text != null && n.text.trim().toLowerCase().equals(w)) return true;
        if (n.hint != null && n.hint.trim().toLowerCase().equals(w)) return true;
        return false;
    }

    static String simpleName(String id) {
        int slash = id.indexOf('/');
        return slash >= 0 ? id.substring(slash + 1) : id;
    }

    static String emptyToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    /** Everything this selector could match on, for the safety gate's keyword scan. */
    public String labelHint() {
        StringBuilder sb = new StringBuilder();
        if (text != null) sb.append(text).append(' ');
        if (textFallback != null) sb.append(textFallback).append(' ');
        if (desc != null) sb.append(desc).append(' ');
        if (hint != null) sb.append(hint).append(' ');
        if (viewId != null) sb.append(simpleName(viewId));
        return sb.toString();
    }

    public String describe() {
        if (viewId != null) return "id=" + simpleName(viewId);
        if (text != null) return "text=\"" + text + "\"";
        if (textFallback != null) return "text~\"" + textFallback + "\"";
        if (desc != null) return "desc~\"" + desc + "\"";
        if (hint != null) return "hint=\"" + hint + "\"";
        return "(empty selector)";
    }
}
