package com.hunar.agent.core;

import java.util.Map;

public final class Condition {
    public String name = "";
    public Selector selector = new Selector();
    public String value;
    public int timeoutMs = 2000;

    public static Condition from(Map<String, Object> m) {
        Condition c = new Condition();
        if (m == null) return c;
        c.name = Y.str(m, "condition", "");
        c.selector = Selector.from(Y.map(m, "selector"));
        c.value = Y.str(m, "value", Y.str(m, "text", null));
        c.timeoutMs = Y.i(m, "timeout_ms", 2000);
        return c;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = Y.map();
        m.put("condition", name);
        if (!selector.isEmpty()) m.put("selector", selector.toMap());
        if (value != null) m.put("value", value);
        m.put("timeout_ms", Integer.valueOf(timeoutMs));
        return m;
    }

    public String describe() {
        StringBuilder sb = new StringBuilder(name);
        if (value != null) sb.append(" \"").append(value).append('"');
        if (!selector.isEmpty()) sb.append(' ').append(selector.describe());
        return sb.toString();
    }
}
