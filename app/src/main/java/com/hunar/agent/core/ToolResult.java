package com.hunar.agent.core;

/** What a tool call hands back to the harness loop and to the thread UI. */
public final class ToolResult {
    public boolean ok = true;
    /** Text the model sees as the observation. */
    public String output = "";
    /** Short line for the trace card. */
    public String preview = "";
    /** Generated code, when the tool produced some (write_code). */
    public String code = "";
    public String language = "";
    public String filename = "";
    /** True when the tool ends the harness turn (a handoff to phone automation, or a final answer). */
    public boolean finish;
    /** Final sentence shown in the thread when finish is true. */
    public String say = "";

    public static ToolResult of(String output) {
        ToolResult r = new ToolResult();
        r.output = output == null ? "" : output;
        r.preview = oneLine(r.output, 160);
        return r;
    }

    public static ToolResult failed(String why) {
        ToolResult r = new ToolResult();
        r.ok = false;
        r.output = why == null ? "" : why;
        r.preview = oneLine(r.output, 160);
        return r;
    }

    static String oneLine(String s, int max) {
        String t = s == null ? "" : s.replace('\n', ' ').replace('\r', ' ').trim();
        return t.length() <= max ? t : t.substring(0, max - 1) + "\u2026";
    }
}
