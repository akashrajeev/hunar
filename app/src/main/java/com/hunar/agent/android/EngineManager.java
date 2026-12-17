package com.hunar.agent.android;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Debug;

import com.hunar.agent.core.InferenceEngine;

/** Owns the one model instance. Loads it only for the slow path and frees it the moment a guard compiles. */
public final class EngineManager {
    public static final String K_LLAMA = "llama";
    public static final String K_LITERT = "litert";
    public static final String K_STUB = "stub";
    public static final String K_LLAMABRO = "llamabro";

    private final Context ctx;
    private final SharedPreferences prefs;
    private InferenceEngine engine;
    private long lastLoadMs;
    private double lastTokPerSec;
    private long pssBefore;
    private long pssAfter;
    private String lastError;

    public EngineManager(Context c) {
        ctx = c.getApplicationContext();
        prefs = ctx.getSharedPreferences("hunar", Context.MODE_PRIVATE);
    }

    public String kind() { return prefs.getString("engine_kind", K_STUB); }

    public void setKind(String k) { prefs.edit().putString("engine_kind", k).apply(); }

    public String endpoint() { return prefs.getString("engine_endpoint", "http://127.0.0.1:8080"); }

    public void setEndpoint(String e) { prefs.edit().putString("engine_endpoint", e).apply(); }

    public String modelPath() { return prefs.getString("engine_model", ""); }

    public void setModelPath(String p) { prefs.edit().putString("engine_model", p).apply(); }

    public boolean managedProcess() { return prefs.getBoolean("engine_managed", false); }

    public void setManagedProcess(boolean b) { prefs.edit().putBoolean("engine_managed", b).apply(); }

    public InferenceEngine create() {
        String k = kind();
        if (K_LLAMA.equals(k)) return new LlamaCppHttpEngine(endpoint(), modelPath(), managedProcess());
        if (K_LITERT.equals(k)) return new LiteRtLmEngineSlot();
        if (K_LLAMABRO.equals(k)) {
            ModelStore ms = new ModelStore(ctx);
            // The model screen stores the attached file under ModelStore; the engine screen's
            // "gguf path" field is only an override for the loopback adapter. Fall back to the
            // attached model so choosing llama-bro never points the loader at an empty path.
            String path = modelPath();
            if (path == null || path.trim().isEmpty() || !new java.io.File(path).isFile()) path = ms.modelPath();
            LlamaBroEngine e = new LlamaBroEngine(ctx, path, ms.mmprojPath());
            e.setBackend(ms.backend().toLowerCase());
            e.setContextTokens(ms.context());
            e.setThreads(ms.threads());
            return e;
        }
        return new StubEngine();
    }

    public InferenceEngine engine() {
        if (engine == null) engine = create();
        return engine;
    }

    public void load() throws Exception {
        pssBefore = pssMb();
        engine = create();
        long t0 = System.currentTimeMillis();
        engine.load();
        lastLoadMs = Math.max(1, System.currentTimeMillis() - t0);
        pssAfter = pssMb();
        lastTokPerSec = engine.tokensPerSecond();
        lastError = null;
    }

    public void unload() {
        if (engine != null) {
            engine.close();
            lastTokPerSec = engine.tokensPerSecond();
        }
        pssAfter = pssMb();
        engine = null;
    }

    public boolean isLoaded() { return engine != null && engine.isLoaded(); }

    public long lastLoadMs() { return lastLoadMs; }

    public double lastTokPerSec() { return lastTokPerSec; }

    public long lastPssBefore() { return pssBefore; }

    public long lastPssAfter() { return pssAfter; }

    public long pssMb() {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            Debug.MemoryInfo[] mi = am.getProcessMemoryInfo(new int[]{android.os.Process.myPid()});
            if (mi != null && mi.length > 0) return mi[0].getTotalPss() / 1024;
        } catch (RuntimeException ignored) {
            // meminfo can be restricted on some builds
        }
        return -1;
    }

    public String lastError() { return lastError; }

    public void setLastError(String e) { lastError = e; }

    public String label() {
        if (K_LLAMA.equals(kind())) return "llama.cpp GGUF";
        if (K_LITERT.equals(kind())) return "LiteRT-LM (slot)";
        if (K_LLAMABRO.equals(kind())) return "llama-bro (llama.cpp b13151)";
        return "stub (no model)";
    }
}
