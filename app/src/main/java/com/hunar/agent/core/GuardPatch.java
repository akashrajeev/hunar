package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The constrained patch the slow path is allowed to emit (blueprint 3.3B).
 * Everything is additive: one guard on one step. No rewrites of the skill.
 */
public final class GuardPatch {
    public String targetStepId = "";
    public String phase = "pre";
    public String whenCondition = "";
    public String whenValue;
    public String whenSelectorViewId;
    public String whySummary = "";
    public final List<Map<String, Object>> fixActions = new ArrayList<Map<String, Object>>();
    public String verifyCondition = "";
    public String verifySelectorViewId;
    /** Text the verify condition looks for (text_present / text_absent). */
    public String verifyValue;
    public int verifyTimeoutMs = 2000;
    public String source = "rule";
    public String failureKind = "";

    public static GuardPatch fromJson(Map<String, Object> m) {
        GuardPatch p = new GuardPatch();
        if (m == null) return p;
        p.targetStepId = Y.str(m, "target_step_id", "");
        p.phase = Y.str(m, "phase", "pre");
        p.whenCondition = Y.str(m, "when_condition", "");
        p.whenValue = Y.str(m, "when_value", null);
        p.whenSelectorViewId = Y.str(m, "when_view_id", Y.str(m, "selector_view_id", null));
        p.whySummary = Y.str(m, "why_summary", "");
        for (Map<String, Object> a : Y.maps(m, "fix_actions")) p.fixActions.add(a);
        p.verifyCondition = Y.str(m, "verify_condition", "");
        p.verifySelectorViewId = Y.str(m, "verify_view_id", null);
        p.verifyValue = Y.str(m, "verify_value", null);
        p.verifyTimeoutMs = Y.i(m, "verify_timeout_ms", 2000);
        p.source = Y.str(m, "source", "model");
        p.failureKind = Y.str(m, "failure_kind", "");
        return p;
    }

    public Map<String, Object> toJsonMap() {
        Map<String, Object> m = Y.map();
        m.put("target_step_id", targetStepId);
        m.put("phase", phase);
        m.put("when_condition", whenCondition);
        if (whenValue != null) m.put("when_value", whenValue);
        if (whenSelectorViewId != null) m.put("when_view_id", whenSelectorViewId);
        m.put("why_summary", whySummary);
        m.put("fix_actions", new ArrayList<Object>(fixActions));
        m.put("verify_condition", verifyCondition);
        if (verifySelectorViewId != null) m.put("verify_view_id", verifySelectorViewId);
        if (verifyValue != null) m.put("verify_value", verifyValue);
        m.put("verify_timeout_ms", Integer.valueOf(verifyTimeoutMs));
        m.put("source", source);
        m.put("failure_kind", failureKind);
        return m;
    }

    public String toJson() {
        return Json.write(toJsonMap());
    }

    public Map<String, Object> toGuardMap(String guardId) {
        Map<String, Object> g = Y.map();
        g.put("id", guardId);
        g.put("attached_to", targetStepId);
        g.put("phase", phase);
        Map<String, Object> when = Y.map();
        when.put("condition", whenCondition);
        if (whenValue != null) when.put("value", whenValue);
        if (whenSelectorViewId != null) when.put("selector", Y.map("view_id", whenSelectorViewId));
        g.put("when", when);
        g.put("why", whySummary);
        List<Object> actions = new ArrayList<Object>();
        for (Map<String, Object> a : fixActions) actions.add(a);
        g.put("do", actions);
        if (verifyCondition != null && !verifyCondition.isEmpty()) {
            Map<String, Object> verify = Y.map();
            verify.put("condition", verifyCondition);
            if (verifySelectorViewId != null) verify.put("selector", Y.map("view_id", verifySelectorViewId));
            if (verifyValue != null) verify.put("value", verifyValue);
            verify.put("timeout_ms", Integer.valueOf(verifyTimeoutMs));
            g.put("verify", verify);
        }
        g.put("origin", source);
        if (failureKind != null && !failureKind.isEmpty()) g.put("failure_kind", failureKind);
        return g;
    }

    /** Copy-on-write: returns a new root with the guard appended and the version bumped. */
    public Map<String, Object> applyTo(Map<String, Object> root, String guardId) {
        Map<String, Object> copy = copy(root);
        List<Object> guards = new ArrayList<Object>(Y.list(copy, "guards"));
        guards.add(toGuardMap(guardId));
        copy.put("guards", guards);
        copy.put("version", Integer.valueOf(Y.i(copy, "version", 1) + 1));
        return copy;
    }

    /** Mono preview for the approval card: the guard exactly as it will land in the file. */
    public String diffPreview() {
        String out = SkillYaml.dump(Y.map("guards", Y.list(toGuardMap("g?"))));
        out = out.replace("- id: g?", "- id: <new>");
        return out.trim();
    }

    public String whyLine() {
        return whySummary == null || whySummary.isEmpty() ? "(no reason recorded)" : whySummary;
    }

    @SuppressWarnings("unchecked")
    static <T> T copy(T o) {
        if (o instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet()) out.put(e.getKey(), copy(e.getValue()));
            return (T) out;
        }
        if (o instanceof List) {
            List<Object> out = new ArrayList<Object>();
            for (Object v : (List<Object>) o) out.add(copy(v));
            return (T) out;
        }
        return o;
    }
}
