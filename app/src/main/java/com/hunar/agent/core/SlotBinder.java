package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Fills {{slot}} templates and reports which required slots are still empty. */
public final class SlotBinder {
    private SlotBinder() {}

    public static String fill(String template, Map<String, String> slots) {
        if (template == null) return null;
        if (slots == null || slots.isEmpty()) return template;
        String out = template;
        for (Map.Entry<String, String> e : slots.entrySet()) {
            String v = e.getValue() == null ? "" : e.getValue();
            out = out.replace("{{" + e.getKey() + "}}", v);
        }
        return out;
    }

    public static List<String> missingRequired(Map<String, Object> slotsSpec, Map<String, String> values) {
        List<String> missing = new ArrayList<String>();
        for (Map.Entry<String, Object> e : slotsSpec.entrySet()) {
            Map<String, Object> spec = Json.asMap(e.getValue());
            if (!Y.b(spec, "required", false)) continue;
            String v = values == null ? null : values.get(e.getKey());
            if (v == null || v.trim().isEmpty()) missing.add(e.getKey());
        }
        return missing;
    }
}
