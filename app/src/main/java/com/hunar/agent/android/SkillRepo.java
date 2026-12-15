package com.hunar.agent.android;

import android.content.Context;
import android.util.Log;

import com.hunar.agent.core.DemoSeed;
import com.hunar.agent.core.Hashing;
import com.hunar.agent.core.Json;
import com.hunar.agent.core.MemoryDoc;
import com.hunar.agent.core.SkillDoc;
import com.hunar.agent.core.SkillYaml;
import com.hunar.agent.core.Y;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The skill library on disk:
 *   files/skills/index.json                     level-0 headers, one line per skill
 *   files/skills/<id>/current.yaml              the live skill
 *   files/skills/<id>/v<N>.yaml                 immutable snapshots
 *   files/skills/<id>/pending.yaml              staged patch, awaiting one-tap approval
 *   files/skills/<id>/pending.meta.json         why, which guard, which failure
 *   files/skills/<id>/skill_ledger.jsonl        append-only, sha-256 per commit
 *   files/memory/USER.txt, DEVICE.txt           bounded frozen memory
 */
public final class SkillRepo {
    public static final String TAG = "HunarRepo";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private final Context ctx;
    private final File root;
    private final File memory;

    public SkillRepo(Context c) {
        ctx = c.getApplicationContext();
        root = new File(ctx.getFilesDir(), "skills");
        memory = new File(ctx.getFilesDir(), "memory");
        if (!root.exists()) root.mkdirs();
        if (!memory.exists()) memory.mkdirs();
    }

    public File dir(String id) {
        File d = new File(root, id);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public List<String> ids() {
        List<String> out = new ArrayList<String>();
        File[] files = root.listFiles();
        if (files == null) return out;
        for (File f : files) if (f.isDirectory()) out.add(f.getName());
        return out;
    }

    public void seedIfEmpty() {
        if (ids().isEmpty()) {
            SkillDoc d = new SkillDoc(DemoSeed.keepSkillV1());
            write(currentFile(DemoSeed.KEEP_ID), d.toYaml());
            write(versionFile(DemoSeed.KEEP_ID, 1), d.toYaml());
            appendLedger(DemoSeed.KEEP_ID, Y.map(
                    "type", "seed",
                    "skill_id", DemoSeed.KEEP_ID,
                    "version", Integer.valueOf(1),
                    "sha256", d.sha256(),
                    "why", "seeded from blueprint 3.3A (Keep example, no guards yet)"));
            seedSettingsSkill();
            writeIndex();
        }
    }

    /**
     * A second app, and no invented resource ids: every selector is text, so ElementBinder resolves
     * it on whatever build of Settings the phone actually ships.
     */
    private void seedSettingsSkill() {
        java.util.Map<String, Object> root = Y.map(
                "skill_id", "open_battery_saver",
                "version", Integer.valueOf(1),
                "target_app", Y.map("package", "com.android.settings", "tested_version_code", Long.valueOf(0)),
                "triggers", Y.map("voice_phrases", Y.list("open battery saver"), "notification_pkg", ""),
                "slots", Y.map(),
                "steps", Y.list(
                        Y.map("id", "s1", "action", "launch_app", "package", "com.android.settings", "net", "none",
                                "wait_for", Y.map("condition", "text_present", "value", "Battery", "timeout_ms", Integer.valueOf(6000))),
                        Y.map("id", "s2", "action", "tap", "net", "none",
                                "selector", Y.map("text", "Battery"),
                                "wait_for", Y.map("condition", "text_present", "value", "Battery Saver", "timeout_ms", Integer.valueOf(5000))),
                        Y.map("id", "s3", "action", "tap", "net", "none",
                                "selector", Y.map("text", "Battery Saver"))),
                "guards", Y.list(),
                "completion_check", Y.list(Y.map("condition", "text_present", "value", "Battery Saver", "timeout_ms", Integer.valueOf(3000))),
                "on_fail", Y.map("action", "halt_notify_and_rollback", "fallback_version", Integer.valueOf(0)));
        SkillDoc d = new SkillDoc(root);
        write(currentFile("open_battery_saver"), d.toYaml());
        write(versionFile("open_battery_saver", 1), d.toYaml());
        appendLedger("open_battery_saver", Y.map(
                "type", "seed", "skill_id", "open_battery_saver", "version", Integer.valueOf(1),
                "sha256", d.sha256(), "why", "second app, text selectors only, resolved at runtime"));
    }

    public String currentYaml(String id) { return read(currentFile(id)); }

    public SkillDoc current(String id) { return SkillDoc.parse(currentYaml(id)); }

    public String versionYaml(String id, int v) { return read(versionFile(id, v)); }

    public int currentVersion(String id) {
        SkillDoc d = current(id);
        return d.version();
    }

    public void writeCurrent(String id, String yaml) {
        write(currentFile(id), yaml);
        SkillDoc d = SkillDoc.parse(yaml);
        write(versionFile(id, d.version()), yaml);
        writeIndex();
    }

    public File pendingFile(String id) { return new File(dir(id), "pending.yaml"); }

    public File pendingMetaFile(String id) { return new File(dir(id), "pending.meta.json"); }

    public void stagePending(String id, String yaml, String guardId, String failureKind, String why, String source) {
        write(pendingFile(id), yaml);
        Map<String, Object> meta = Y.map(
                "guard_id", guardId,
                "failure_kind", failureKind == null ? "" : failureKind,
                "why", why == null ? "" : why,
                "source", source == null ? "rule" : source,
                "ts", Long.valueOf(System.currentTimeMillis()));
        write(pendingMetaFile(id), Json.write(meta));
    }

    public boolean hasPending(String id) { return pendingFile(id).exists(); }

    public String pendingYaml(String id) { return read(pendingFile(id)); }

    public Map<String, Object> pendingMeta(String id) {
        return Json.asMap(Json.parse(read(pendingMetaFile(id)) == null ? "{}" : read(pendingMetaFile(id))));
    }

    public void discardPending(String id) {
        pendingFile(id).delete();
        pendingMetaFile(id).delete();
    }

    /** Promotes the staged patch: new current, new snapshot, sha-256 appended to the ledger. */
    public int commitPending(String id) {
        String yaml = pendingYaml(id);
        if (yaml == null) return -1;
        Map<String, Object> meta = pendingMeta(id);
        SkillDoc d = SkillDoc.parse(yaml);
        write(currentFile(id), yaml);
        write(versionFile(id, d.version()), yaml);
        appendLedger(id, Y.map(
                "type", "guard",
                "skill_id", id,
                "version", Integer.valueOf(d.version()),
                "sha256", Hashing.sha256(yaml),
                "guard_id", Y.str(meta, "guard_id", ""),
                "failure_kind", Y.str(meta, "failure_kind", ""),
                "why", Y.str(meta, "why", ""),
                "source", Y.str(meta, "source", "")));
        discardPending(id);
        writeIndex();
        return d.version();
    }

    /** Auto-rollback to the last good version. Used when a check fails after a commit. */
    public boolean rollback(String id) {
        int v = currentVersion(id);
        if (v <= 1) return false;
        String prev = versionYaml(id, v - 1);
        if (prev == null) return false;
        write(currentFile(id), prev);
        appendLedger(id, Y.map(
                "type", "rollback",
                "skill_id", id,
                "from_version", Integer.valueOf(v),
                "to_version", Integer.valueOf(v - 1),
                "sha256", Hashing.sha256(prev),
                "why", "check failed after run, rolled back to the last good version"));
        writeIndex();
        return true;
    }

    public void appendLedger(String id, Map<String, Object> entry) {
        Map<String, Object> e = new LinkedHashMap<String, Object>(entry);
        if (!e.containsKey("ts")) e.put("ts", Long.valueOf(System.currentTimeMillis()));
        append(new File(dir(id), "skill_ledger.jsonl"), Json.write(e) + "\n");
    }

    public List<Map<String, Object>> ledger(String id) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        String text = read(new File(dir(id), "skill_ledger.jsonl"));
        if (text == null) return out;
        for (String line : text.split("\n")) {
            if (line.trim().isEmpty()) continue;
            try {
                out.add(Json.asMap(Json.parse(line)));
            } catch (RuntimeException e) {
                Log.w(TAG, "bad ledger line: " + e.getMessage());
            }
        }
        return out;
    }

    public void writeIndex() {
        List<Object> entries = new ArrayList<Object>();
        for (String id : ids()) {
            String yaml = currentYaml(id);
            if (yaml == null) continue;
            entries.add(SkillDoc.parse(yaml).indexHeader());
        }
        write(new File(root, "index.json"), Json.write(entries));
    }

    public List<Map<String, Object>> index() {
        String text = read(new File(root, "index.json"));
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        if (text == null) return out;
        try {
            Object o = Json.parse(text);
            for (Object v : (List<?>) o) out.add(Json.asMap(v));
        } catch (RuntimeException e) {
            Log.w(TAG, "bad index: " + e.getMessage());
        }
        return out;
    }

    // memory
    public String userMemory() {
        String s = read(new File(memory, "USER.txt"));
        return s == null ? "" : s;
    }

    public String deviceMemory() {
        String s = read(new File(memory, "DEVICE.txt"));
        return s == null ? "" : s;
    }

    public void appendDeviceFact(String fact) {
        File f = new File(memory, "DEVICE.txt");
        String cur = read(f);
        String next = MemoryDoc.append(cur, fact);
        if (!next.equals(cur)) write(f, next);
    }

    public void appendUserFact(String fact) {
        File f = new File(memory, "USER.txt");
        String cur = read(f);
        String next = MemoryDoc.append(cur, fact);
        if (!next.equals(cur)) write(f, next);
    }

    // files
    File currentFile(String id) { return new File(dir(id), "current.yaml"); }

    File versionFile(String id, int v) { return new File(dir(id), "v" + v + ".yaml"); }

    static String read(File f) {
        if (f == null || !f.exists()) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return new String(out.toByteArray(), UTF8);
        } catch (IOException e) {
            Log.w(TAG, "read failed " + f + ": " + e.getMessage());
            return null;
        }
    }

    static void write(File f, String text) {
        try {
            f.getParentFile().mkdirs();
            FileOutputStream out = new FileOutputStream(f, false);
            out.write(text.getBytes(UTF8));
            out.close();
        } catch (IOException e) {
            Log.w(TAG, "write failed " + f + ": " + e.getMessage());
        }
    }

    static void append(File f, String text) {
        try {
            f.getParentFile().mkdirs();
            FileOutputStream out = new FileOutputStream(f, true);
            out.write(text.getBytes(UTF8));
            out.close();
        } catch (IOException e) {
            Log.w(TAG, "append failed " + f + ": " + e.getMessage());
        }
    }
}
