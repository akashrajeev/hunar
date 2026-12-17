package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Resolves a step's target on whatever screen is actually in front of us, in a fixed order:
 * resource id, then visible text, then content description, then any editable node that fits the
 * slot's role. A miss does not stop the run when something on screen safely fits: the step binds to
 * what is there and says so in plain words.
 */
public final class ElementBinder {
    public static final String BY_ID = "id";
    public static final String BY_TEXT = "text";
    public static final String BY_DESC = "description";
    public static final String BY_HINT = "hint";
    public static final String BY_ROLE = "position";

    public static final class Binding {
        public PrunedNode node;
        public String how = "";
        public String note = "";

        public boolean found() { return node != null; }

        public boolean exact() { return BY_ID.equals(how); }
    }

    private ElementBinder() {}

    public static Binding bind(Selector s, PruneResult t, boolean wantsEditable, int slotIndex) {
        Binding b = new Binding();
        if (t == null) return b;

        if (s != null && s.viewId != null) {
            Selector byId = Selector.byViewId(s.viewId);
            PrunedNode n = byId.pick(t);
            if (n != null) {
                b.node = n;
                b.how = BY_ID;
                return b;
            }
        }
        if (s != null && s.text != null) {
            List<PrunedNode> hits = t.find(s.text, false);
            PrunedNode n = one(hits);
            if (n != null) {
                b.node = n;
                b.how = BY_TEXT;
                b.note = "I found it by the words on screen, not by its id.";
                return b;
            }
        }
        if (s != null && s.textFallback != null) {
            List<PrunedNode> hits = t.find(s.textFallback, true);
            PrunedNode n = one(hits);
            if (n != null) {
                b.node = n;
                b.how = BY_TEXT;
                b.note = "I found it by the words on screen, not by its id.";
                return b;
            }
        }
        if (s != null && s.desc != null) {
            for (PrunedNode p : t.nodes) {
                if (p.desc != null && p.desc.toLowerCase().contains(s.desc.toLowerCase())) {
                    b.node = p;
                    b.how = BY_DESC;
                    b.note = "I found it by its description.";
                    return b;
                }
            }
        }
        if (s != null && s.hint != null) {
            for (PrunedNode p : t.nodes) {
                if (p.hint != null && p.hint.trim().equalsIgnoreCase(s.hint.trim()) && p.enabled && !p.occluded) {
                    b.node = p;
                    b.how = BY_HINT;
                    b.note = "I found it by the words in the field.";
                    return b;
                }
            }
        }
        if (wantsEditable) {
            List<PrunedNode> edits = new ArrayList<PrunedNode>();
            for (PrunedNode p : t.nodes) if (p.editable && p.enabled && !p.occluded) edits.add(p);
            if (edits.size() == 1) {
                b.node = edits.get(0);
                b.how = BY_ROLE;
                b.note = "I used the only field on screen.";
                return b;
            }
            if (edits.size() > 1 && slotIndex >= 0 && slotIndex < edits.size()) {
                b.node = edits.get(slotIndex);
                b.how = BY_ROLE;
                b.note = "I used field " + (slotIndex + 1) + " of " + edits.size() + " on screen.";
                return b;
            }
        }
        b.note = "Nothing on screen matches this step.";
        return b;
    }

    static PrunedNode one(List<PrunedNode> hits) {
        List<PrunedNode> usable = new ArrayList<PrunedNode>();
        for (PrunedNode n : hits) if (n.enabled && !n.occluded) usable.add(n);
        if (usable.size() == 1) return usable.get(0);
        // A calculator display and the button with the same digit both say "1". When several rows
        // share the label but exactly one is actionable, that one is the control, not an ambiguity.
        if (usable.size() > 1) {
            PrunedNode act = null;
            int count = 0;
            for (PrunedNode n : usable) if (n.clickable || n.editable) { act = n; count++; }
            if (count == 1) return act;
        }
        if (usable.isEmpty() && hits.size() == 1) return hits.get(0);
        return null;
    }
}
