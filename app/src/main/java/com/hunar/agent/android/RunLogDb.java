package com.hunar.agent.android;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import com.hunar.agent.core.Json;
import com.hunar.agent.core.RunRecord;
import com.hunar.agent.core.Y;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Offline run log in SQLite. FTS5 is used when the device's SQLite has it, otherwise search
 * falls back to LIKE. Plain SQLite rather than Room: no annotation processor, no extra deps.
 */
public final class RunLogDb extends SQLiteOpenHelper {
    private static final String TAG = "HunarRunLog";
    private static final String NAME = "hunar.db";
    private static final int VERSION = 1;
    private boolean fts;

    public RunLogDb(Context c) {
        super(c.getApplicationContext(), NAME, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE runs (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, skill_id TEXT,"
                + " skill_version INTEGER, path TEXT, ok INTEGER, failure_kind TEXT, failure_message TEXT,"
                + " steps INTEGER, guards TEXT, latency_ms INTEGER, llm_loaded INTEGER, prompt_chars INTEGER, note TEXT)");
        try {
            db.execSQL("CREATE VIRTUAL TABLE runs_fts USING fts5(skill_id, failure_kind, note)");
            fts = true;
        } catch (RuntimeException e) {
            fts = false;
            Log.i(TAG, "FTS5 not available on this build, using LIKE: " + e.getMessage());
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS runs");
        onCreate(db);
    }

    public void insert(RunRecord r) {
        try {
            SQLiteDatabase db = getWritableDatabase();
            ContentValues v = new ContentValues();
            v.put("ts", r.ts);
            v.put("skill_id", r.skillId);
            v.put("skill_version", r.skillVersion);
            v.put("path", r.path);
            v.put("ok", r.ok ? 1 : 0);
            v.put("failure_kind", r.failureKind);
            v.put("failure_message", r.failureMessage);
            v.put("steps", r.stepsRun);
            v.put("guards", join(r.guardsFired));
            v.put("latency_ms", r.latencyMs);
            v.put("llm_loaded", r.llmLoaded ? 1 : 0);
            v.put("prompt_chars", r.promptChars);
            v.put("note", r.note);
            db.insert("runs", null, v);
            if (fts) {
                ContentValues f = new ContentValues();
                f.put("skill_id", r.skillId);
                f.put("failure_kind", r.failureKind == null ? "" : r.failureKind);
                f.put("note", (r.note == null ? "" : r.note) + " " + (r.failureMessage == null ? "" : r.failureMessage));
                try {
                    db.insert("runs_fts", null, f);
                } catch (RuntimeException e) {
                    fts = false;
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "insert failed: " + e.getMessage());
        }
    }

    public List<Map<String, Object>> all(int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        try {
            SQLiteDatabase db = getReadableDatabase();
            Cursor c = db.rawQuery("SELECT ts, skill_id, skill_version, path, ok, failure_kind, failure_message,"
                    + " steps, guards, latency_ms, llm_loaded, prompt_chars, note FROM runs ORDER BY ts DESC LIMIT " + limit, null);
            while (c.moveToNext()) {
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                m.put("ts", Long.valueOf(c.getLong(0)));
                m.put("skill_id", c.getString(1));
                m.put("skill_version", Integer.valueOf(c.getInt(2)));
                m.put("path", c.getString(3));
                m.put("ok", Boolean.valueOf(c.getInt(4) == 1));
                m.put("failure_kind", c.getString(5));
                m.put("failure_message", c.getString(6));
                m.put("steps", Integer.valueOf(c.getInt(7)));
                List<Object> guards = new ArrayList<Object>();
                String g = c.getString(8);
                if (g != null && !g.isEmpty()) for (String s : g.split(",")) guards.add(s);
                m.put("guards_fired", guards);
                m.put("latency_ms", Long.valueOf(c.getLong(9)));
                m.put("llm_loaded", Boolean.valueOf(c.getInt(10) == 1));
                m.put("prompt_chars", Integer.valueOf(c.getInt(11)));
                m.put("note", c.getString(12));
                out.add(m);
            }
            c.close();
        } catch (RuntimeException e) {
            Log.w(TAG, "read failed: " + e.getMessage());
        }
        return out;
    }

    public List<Map<String, Object>> search(String q, int limit) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        try {
            SQLiteDatabase db = getReadableDatabase();
            Cursor c;
            if (fts) {
                c = db.rawQuery("SELECT r.ts, r.skill_id, r.path, r.ok, r.failure_kind, r.latency_ms FROM runs r"
                        + " JOIN runs_fts f ON f.rowid = r.id WHERE runs_fts MATCH ? ORDER BY r.ts DESC LIMIT " + limit,
                        new String[]{q});
            } else {
                String like = "%" + q + "%";
                c = db.rawQuery("SELECT ts, skill_id, path, ok, failure_kind, latency_ms FROM runs"
                        + " WHERE skill_id LIKE ? OR failure_kind LIKE ? OR note LIKE ? ORDER BY ts DESC LIMIT " + limit,
                        new String[]{like, like, like});
            }
            while (c.moveToNext()) {
                Map<String, Object> m = new LinkedHashMap<String, Object>();
                m.put("ts", Long.valueOf(c.getLong(0)));
                m.put("skill_id", c.getString(1));
                m.put("path", c.getString(2));
                m.put("ok", Boolean.valueOf(c.getInt(3) == 1));
                m.put("failure_kind", c.getString(4));
                m.put("latency_ms", Long.valueOf(c.getLong(5)));
                out.add(m);
            }
            c.close();
        } catch (RuntimeException e) {
            Log.w(TAG, "search failed: " + e.getMessage());
        }
        return out;
    }

    public boolean ftsAvailable() { return fts; }

    static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.toString();
    }
}
