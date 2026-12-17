package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The tools the local model may call. Pure logic: the Android layer registers handlers, the JVM
 * harness registers fakes, and the loop treats them the same.
 */
public final class ToolRegistry {

    public interface Handler {
        ToolResult call(Map<String, Object> args) throws Exception;
    }

    private static final class Entry {
        final ToolSpec spec;
        final Handler handler;

        Entry(ToolSpec spec, Handler handler) {
            this.spec = spec;
            this.handler = handler;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<String, Entry>();

    public ToolRegistry register(ToolSpec spec, Handler handler) {
        if (spec != null && spec.name != null && !spec.name.isEmpty()) {
            entries.put(spec.name, new Entry(spec, handler));
        }
        return this;
    }

    public boolean has(String name) { return entries.containsKey(name); }

    public ToolSpec spec(String name) {
        Entry e = entries.get(name);
        return e == null ? null : e.spec;
    }

    public List<ToolSpec> specs() {
        List<ToolSpec> out = new ArrayList<ToolSpec>();
        for (Entry e : entries.values()) out.add(e.spec);
        return out;
    }

    public ToolResult call(String name, Map<String, Object> args) {
        Entry e = entries.get(name);
        if (e == null) return ToolResult.failed("There is no tool called \"" + name + "\".");
        try {
            ToolResult r = e.handler.call(args == null ? new LinkedHashMap<String, Object>() : args);
            return r == null ? ToolResult.failed("That tool returned nothing.") : r;
        } catch (Exception ex) {
            String m = ex.getMessage();
            return ToolResult.failed("The tool failed: " + (m == null || m.trim().isEmpty() ? ex.getClass().getSimpleName() : m));
        }
    }

    /** The tool catalogue as the model reads it in the prompt. */
    public String describeForPrompt() {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries.values()) {
            sb.append("- ").append(e.spec.name).append(" ").append(e.spec.args).append(" (net:")
                    .append(e.spec.net).append("): ").append(e.spec.description).append('\n');
        }
        return sb.toString();
    }
}
