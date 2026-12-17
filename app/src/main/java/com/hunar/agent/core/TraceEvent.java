package com.hunar.agent.core;

import java.util.Map;

/** One row in the agent thread: a tool call, a guard, a screen read, a pause, a commit. */
public final class TraceEvent {
    public static final String SCREEN_READ = "screen_read";
    public static final String ACTION = "action";
    public static final String GUARD = "guard";
    public static final String PAUSE = "pause";
    public static final String GUARD_STAGED = "guard_staged";
    public static final String COMMIT = "commit";
    public static final String NOTE = "note";
    public static final String VISION = "vision";
    public static final String SAY = "say";
    public static final String SUMMARY = "summary";
    /** One structured tool call in the all-in-one harness. */
    public static final String TOOL = "tool";

    public String kind = ACTION;
    public String runId = "";
    public String stepId = "";
    public String action = "";
    public String target = "";
    public String result = "";
    public boolean ok = true;
    public long latencyMs;
    public String detail = "";
    public long ts = System.currentTimeMillis();

    /** Run summary only: how the job was executed, so the view can show the contrast. */
    public String path = "";
    public boolean modelConsulted;
    public int promptChars;
    public int guardsFired;

    /** Tool events: network policy ("none"/"fetch"), generated code and its metadata. */
    public String net = "";
    public String code = "";
    public String language = "";
    public String filename = "";

    public TraceEvent() {}

    public TraceEvent(String kind, String stepId, String action, String target, String result, boolean ok, long latencyMs) {
        this.kind = kind;
        this.stepId = stepId;
        this.action = action;
        this.target = target;
        this.result = result;
        this.ok = ok;
        this.latencyMs = latencyMs;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = Y.map();
        m.put("ts", Long.valueOf(ts));
        m.put("kind", kind);
        m.put("run_id", runId);
        m.put("step_id", stepId);
        m.put("action", action);
        m.put("target", target);
        m.put("result", result);
        m.put("ok", Boolean.valueOf(ok));
        m.put("latency_ms", Long.valueOf(latencyMs));
        if (detail != null && !detail.isEmpty()) m.put("detail", detail);
        return m;
    }

    public static TraceEvent fromMap(Map<String, Object> m) {
        TraceEvent e = new TraceEvent();
        e.ts = Json.l(m, "ts", System.currentTimeMillis());
        e.kind = Y.str(m, "kind", ACTION);
        e.runId = Y.str(m, "run_id", "");
        e.stepId = Y.str(m, "step_id", "");
        e.action = Y.str(m, "action", "");
        e.target = Y.str(m, "target", "");
        e.result = Y.str(m, "result", "");
        e.ok = Y.b(m, "ok", true);
        e.latencyMs = Json.l(m, "latency_ms", 0);
        e.detail = Y.str(m, "detail", "");
        return e;
    }

    /** The row as the thread prints it: "s4  type  id=edit_note_text  stop". */
    public String line() {
        StringBuilder sb = new StringBuilder();
        if (!stepId.isEmpty()) sb.append(stepId).append("  ");
        if (!action.isEmpty()) sb.append(action).append("  ");
        if (!target.isEmpty()) sb.append(target).append("  ");
        sb.append(result);
        if (latencyMs > 0) sb.append(' ').append(latencyMs).append("ms");
        return sb.toString();
    }
}
