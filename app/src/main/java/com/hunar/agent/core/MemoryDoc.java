package com.hunar.agent.core;

/** Frozen, size-capped memory file (USER.txt / DEVICE.txt). Oldest lines drop first. */
public final class MemoryDoc {
    public static final int CAP = 2000;
    private MemoryDoc() {}

    public static String append(String current, String fact) {
        String base = current == null ? "" : current;
        if (fact == null || fact.trim().isEmpty()) return trim(base);
        String next = base.isEmpty() ? "- " + fact.trim() : base + "\n- " + fact.trim();
        return trim(next);
    }

    public static String trim(String text) {
        if (text == null) return "";
        if (text.length() <= CAP) return text;
        String[] lines = text.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = lines.length - 1; i >= 0; i--) {
            if (sb.length() + lines[i].length() + 1 > CAP) break;
            sb.insert(0, lines[i] + (sb.length() == 0 ? "" : "\n"));
        }
        return sb.toString();
    }

    public static boolean contains(String doc, String fact) {
        return doc != null && fact != null && doc.toLowerCase().contains(fact.trim().toLowerCase());
    }
}
