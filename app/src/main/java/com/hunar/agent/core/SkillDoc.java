package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Typed read/write access over the skill YAML. Unknown keys are preserved. */
public final class SkillDoc {
    public final Map<String, Object> root;

    public SkillDoc(Map<String, Object> root) {
        this.root = root == null ? Y.map() : root;
    }

    public static SkillDoc parse(String yaml) {
        return new SkillDoc(SkillYaml.load(yaml));
    }

    public String toYaml() {
        return SkillYaml.dump(root);
    }

    public String id() { return Y.str(root, "skill_id", ""); }

    public int version() { return Y.i(root, "version", 1); }

    public void setVersion(int v) { root.put("version", Integer.valueOf(v)); }

    public String title() {
        String t = Y.str(root, "title", "");
        if (!t.isEmpty()) return t;
        String id = id();
        return id.isEmpty() ? "untitled" : id.replace('_', ' ');
    }

    /** shipped: written by hand. learned: compiled from a correction the user gave. */
    public String origin() { return Y.str(root, "origin", "learned"); }

    public boolean isShipped() { return ShippedSkills.ORIGIN.equals(origin()); }

    public String appLabel() {
        String l = Y.str(root, "app_label", "");
        if (!l.isEmpty()) return l;
        String pkg = targetPkg();
        int dot = pkg.lastIndexOf('.');
        return dot > 0 && dot < pkg.length() - 1 ? pkg.substring(dot + 1) : pkg;
    }

    public String targetPkg() { return Y.str(Y.map(root, "target_app"), "package", ""); }

    public long testedVersionCode() { return Json.l(Y.map(root, "target_app"), "tested_version_code", 0L); }

    public List<Map<String, Object>> steps() { return Y.maps(root, "steps"); }

    public List<Map<String, Object>> guards() { return Y.maps(root, "guards"); }

    public void setGuards(List<Map<String, Object>> guards) {
        List<Object> l = new ArrayList<Object>();
        l.addAll(guards);
        root.put("guards", l);
    }

    public List<Map<String, Object>> completion() { return Y.maps(root, "completion_check"); }

    public Map<String, Object> onFail() { return Y.map(root, "on_fail"); }

    public Map<String, Object> slots() { return Y.map(root, "slots"); }

    public List<Object> voicePhrases() { return Y.list(Y.map(root, "triggers"), "voice_phrases"); }

    public String notificationPkg() { return Y.str(Y.map(root, "triggers"), "notification_pkg", ""); }

    public int guardCount() { return guards().size(); }

    public Map<String, Object> stepById(String id) {
        for (Map<String, Object> s : steps()) if (id.equals(Y.str(s, "id"))) return s;
        return null;
    }

    public List<Map<String, Object>> guardsFor(String stepId, String phase) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> g : guards()) {
            if (!stepId.equals(Y.str(g, "attached_to"))) continue;
            String p = Y.str(g, "phase", "pre");
            if (p.equals(phase)) out.add(g);
        }
        return out;
    }

    /** Level-0 header used by the router: ~50 bytes per skill, no full file read. */
    public Map<String, Object> indexHeader() {
        Map<String, Object> m = Y.map();
        m.put("skill_id", id());
        m.put("version", Integer.valueOf(version()));
        m.put("title", title());
        m.put("app_label", appLabel());
        m.put("package", targetPkg());
        m.put("guards", Integer.valueOf(guardCount()));
        m.put("voice_phrases", voicePhrases());
        m.put("notification_pkg", notificationPkg());
        return m;
    }

    public String sha256() { return Hashing.sha256(toYaml()); }
}
