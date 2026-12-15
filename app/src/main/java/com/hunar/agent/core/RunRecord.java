package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One row of the run ledger and the metrics screen. */
public final class RunRecord {
    public String skillId = "";
    public int skillVersion;
    public String path = "fast";
    public boolean ok;
    public String failureKind;
    public String failureMessage;
    public int stepsRun;
    public final List<String> guardsFired = new ArrayList<String>();
    public long latencyMs;
    public boolean llmLoaded;
    public int promptChars;
    public String note = "";
    public long ts = System.currentTimeMillis();

    public Map<String, Object> toMap() {
        Map<String, Object> m = Y.map();
        m.put("ts", Long.valueOf(ts));
        m.put("skill_id", skillId);
        m.put("skill_version", Integer.valueOf(skillVersion));
        m.put("path", path);
        m.put("ok", Boolean.valueOf(ok));
        if (failureKind != null) m.put("failure_kind", failureKind);
        if (failureMessage != null) m.put("failure_message", failureMessage);
        m.put("steps", Integer.valueOf(stepsRun));
        List<Object> g = new ArrayList<Object>();
        g.addAll(guardsFired);
        m.put("guards_fired", g);
        m.put("latency_ms", Long.valueOf(latencyMs));
        m.put("llm_loaded", Boolean.valueOf(llmLoaded));
        m.put("prompt_chars", Integer.valueOf(promptChars));
        if (!note.isEmpty()) m.put("note", note);
        return m;
    }

    public String toJsonLine() {
        return Json.write(toMap());
    }

    public static RunRecord fromMap(Map<String, Object> m) {
        RunRecord r = new RunRecord();
        r.ts = Json.l(m, "ts", System.currentTimeMillis());
        r.skillId = Y.str(m, "skill_id", "");
        r.skillVersion = Y.i(m, "skill_version", 0);
        r.path = Y.str(m, "path", "fast");
        r.ok = Y.b(m, "ok", false);
        r.failureKind = Y.str(m, "failure_kind", null);
        r.failureMessage = Y.str(m, "failure_message", null);
        r.stepsRun = Y.i(m, "steps", 0);
        for (Object o : Y.list(m, "guards_fired")) r.guardsFired.add(String.valueOf(o));
        r.latencyMs = Json.l(m, "latency_ms", 0);
        r.llmLoaded = Y.b(m, "llm_loaded", false);
        r.promptChars = Y.i(m, "prompt_chars", 0);
        r.note = Y.str(m, "note", "");
        return r;
    }

    /** "0 MB LLM - guard g1 fired - 4.2s" line for the banner. */
    public String banner() {
        StringBuilder sb = new StringBuilder();
        sb.append(ok ? "Fast path" : "Stopped");
        sb.append(" v").append(skillVersion);
        if (!guardsFired.isEmpty()) sb.append(" - guard ").append(guardsFired.get(0)).append(" fired");
        sb.append(llmLoaded ? " - model loaded" : " - 0 MB LLM");
        sb.append(" - ").append(String.format(java.util.Locale.US, "%.1fs", latencyMs / 1000.0));
        return sb.toString();
    }
}
