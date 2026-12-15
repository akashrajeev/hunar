package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;

/** Output of one screen read: the compact tree plus the numbers the metrics screen reports. */
public final class PruneResult {
    public String pkg = "";
    public final List<PrunedNode> nodes = new ArrayList<PrunedNode>();
    public int rawNodeCount;
    public int rawCharCount;
    public boolean imeOpen;
    public int imeTopY;
    public boolean truncated;
    public long tookMs;

    public int prunedCount() { return nodes.size(); }

    public int promptChars() { return promptText().length(); }

    public int approxTokens() { return promptChars() / 4; }

    public double reductionPercent() {
        if (rawCharCount <= 0) return 0;
        return 100.0 * (1.0 - ((double) promptChars() / (double) rawCharCount));
    }

    public String promptText() {
        StringBuilder sb = new StringBuilder();
        sb.append("APP: ").append(pkg);
        if (imeOpen) sb.append(" | IME_OPEN: true (y>=").append(imeTopY).append(')');
        else sb.append(" | IME_OPEN: false");
        if (truncated) sb.append(" | TRUNCATED");
        for (PrunedNode n : nodes) sb.append('\n').append(n.line());
        return sb.toString();
    }

    public PrunedNode byIdx(int idx) {
        for (PrunedNode n : nodes) if (n.idx == idx) return n;
        return null;
    }

    public List<PrunedNode> find(String text, boolean contains) {
        List<PrunedNode> out = new ArrayList<PrunedNode>();
        if (text == null || text.trim().isEmpty()) return out;
        String needle = text.trim().toLowerCase();
        for (PrunedNode n : nodes) {
            String hay = (n.label() + " " + n.viewId + " " + n.hint + " " + n.desc).toLowerCase();
            boolean hit = contains ? hay.contains(needle) : n.label().equalsIgnoreCase(needle);
            if (hit) out.add(n);
        }
        return out;
    }

    public boolean hasTextContaining(String text) {
        return !find(text, true).isEmpty();
    }
}
