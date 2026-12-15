package com.hunar.agent.core;

import java.util.Map;

/** The seeded first skill: one real job in Google Keep, no guards yet. */
public final class DemoSeed {
    public static final String KEEP_ID = "log_update_to_keep";

    private DemoSeed() {}

    public static Map<String, Object> keepSkillV1() {
        return Y.map(
                "skill_id", KEEP_ID,
                "title", "Log an update to Keep",
                "origin", ShippedSkills.ORIGIN,
                "app_label", "Keep",
                "version", Integer.valueOf(1),
                "target_app", Y.map("package", "com.google.android.keep", "tested_version_code", Long.valueOf(52640120L)),
                "triggers", Y.map(
                        "voice_phrases", Y.list("save update to keep", "log note"),
                        "notification_pkg", "com.whatsapp"),
                "slots", Y.map(
                        "title", Y.map("type", "text", "required", Boolean.TRUE),
                        "body", Y.map("type", "text", "required", Boolean.TRUE)),
                "steps", Y.list(
                        Y.map("id", "s1", "action", "launch_app", "package", "com.google.android.keep", "net", "none",
                                "wait_for", Y.map("condition", "view_id_present", "value", "new_note_button", "timeout_ms", Integer.valueOf(5000))),
                        Y.map("id", "s2", "action", "tap", "net", "none",
                                "selector", Y.map("view_id", "com.google.android.keep:id/new_note_button", "text_fallback", "Take a note")),
                        Y.map("id", "s3", "action", "type", "net", "none", "value", "{{title}}",
                                "selector", Y.map("view_id", "com.google.android.keep:id/editable_title")),
                        Y.map("id", "s4", "action", "type", "net", "none", "value", "{{body}}",
                                "selector", Y.map("view_id", "com.google.android.keep:id/edit_note_text"))),
                "guards", Y.list(),
                "completion_check", Y.list(Y.map("condition", "text_present", "value", "{{title}}", "timeout_ms", Integer.valueOf(3000))),
                "on_fail", Y.map("action", "halt_notify_and_rollback", "fallback_version", Integer.valueOf(0)));
    }

    public static String keepSkillV1Yaml() {
        return SkillYaml.dump(keepSkillV1());
    }
}
