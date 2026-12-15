package com.hunar.agent.android;

import android.util.Log;

import com.hunar.agent.core.InferenceEngine;
import com.hunar.agent.core.Json;
import com.hunar.agent.core.Y;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;

/**
 * The GGUF path: llama.cpp's llama-server, which is what the blueprint lists as the backup runtime
 * (Qwen 3.5 4B Q4_K_M, 2.71 GB). The app talks to it over loopback HTTP.
 *
 * Two modes:
 *  - external: you run llama-server yourself (Termux, or adb forward from a laptop) and point the app at it.
 *  - managed:  the app starts a bundled llama-server binary it finds at filesDir/bin/llama-server and
 *              kills that process on close(), which is the real unload. Requires a binary in place;
 *              this path is code-complete but untested on a device.
 */
public final class LlamaCppHttpEngine implements InferenceEngine {
    private static final String TAG = "HunarLlama";

    private final String baseUrl;
    private final String modelPath;
    private final boolean managed;
    private Process process;
    private long loadMs;
    private double tokPerSec;
    private int ceiling = 2048;
    private boolean loaded;

    public LlamaCppHttpEngine(String baseUrl, String modelPath, boolean managed) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.modelPath = modelPath;
        this.managed = managed;
    }

    @Override
    public String name() {
        return managed ? "llama.cpp server (app-managed process)" : "llama.cpp server (external)";
    }

    @Override
    public void load() throws Exception {
        long t0 = System.currentTimeMillis();
        if (managed) startProcess();
        Exception last = null;
        for (int i = 0; i < 40; i++) {
            try {
                String health = get(baseUrl + "/health", 1500);
                if (health != null && health.contains("ok")) {
                    loaded = true;
                    loadMs = System.currentTimeMillis() - t0;
                    return;
                }
            } catch (Exception e) {
                last = e;
            }
            Thread.sleep(250);
        }
        loaded = false;
        throw new IllegalStateException("llama-server not reachable at " + baseUrl
                + (last == null ? "" : " (" + last.getMessage() + ")"));
    }

    private void startProcess() throws Exception {
        java.io.File model = modelPath == null || modelPath.isEmpty() ? null : new java.io.File(modelPath);
        java.io.File dir = model == null ? new java.io.File(".") : model.getParentFile();
        java.io.File bin = new java.io.File(dir, "llama-server");
        if (!bin.exists()) {
            throw new IllegalStateException("no llama-server binary next to the model: " + bin.getAbsolutePath());
        }
        ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath(),
                "-m", modelPath,
                "--host", "127.0.0.1", "--port", "8080",
                "-c", "4096", "-ngl", "99", "--jinja");
        pb.redirectErrorStream(true);
        process = pb.start();
        Log.i(TAG, "started llama-server process");
    }

    @Override
    public String complete(String prompt, int maxTokens) throws Exception {
        if (!loaded) throw new IllegalStateException("model not loaded");
        long t0 = System.currentTimeMillis();
        Map<String, Object> body = Y.map(
                "prompt", prompt,
                "n_predict", Integer.valueOf(Math.min(maxTokens, ceiling)),
                "temperature", Integer.valueOf(0),
                "top_k", Integer.valueOf(1),
                "stream", Boolean.FALSE,
                "cache_prompt", Boolean.TRUE,
                "stop", Y.list("\n\nUser:", "</s>"));
        String reply = post(baseUrl + "/completion", Json.write(body), 120000);
        Map<String, Object> m = Json.asMap(Json.parse(reply));
        String content = Y.str(m, "content", "");
        int predicted = Y.i(m, "tokens_predicted", 0);
        long ms = Math.max(1, System.currentTimeMillis() - t0);
        if (predicted > 0) tokPerSec = predicted * 1000.0 / ms;
        return content;
    }

    @Override
    public void close() {
        loaded = false;
        if (process != null) {
            try {
                process.destroy();
                process.waitFor();
            } catch (Exception e) {
                Log.w(TAG, "could not stop llama-server: " + e.getMessage());
            }
            process = null;
        }
    }

    @Override
    public boolean isLoaded() { return loaded; }

    @Override
    public long loadMillis() { return loadMs; }

    @Override
    public double tokensPerSecond() { return tokPerSec; }

    @Override
    public int tokenCeiling() { return ceiling; }

    private String get(String url, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setRequestMethod("GET");
        int code = c.getResponseCode();
        if (code >= 400) return null;
        return readAll(c);
    }

    private String post(String url, String body, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(timeoutMs);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        OutputStream out = c.getOutputStream();
        out.write(body.getBytes("UTF-8"));
        out.close();
        int code = c.getResponseCode();
        if (code >= 400) throw new IllegalStateException("llama-server HTTP " + code);
        return readAll(c);
    }

    private static String readAll(HttpURLConnection c) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close();
        return sb.toString();
    }
}
