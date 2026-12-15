package com.hunar.agent.android;

import com.hunar.agent.core.InferenceEngine;

/**
 * No model at all. It replies with a fixed "give up" action so the slow path is exercisable
 * end to end without weights. Every run that uses it is labelled stub in the metrics screen.
 */
public final class StubEngine implements InferenceEngine {
    private boolean loaded;
    private long t0;

    @Override
    public String name() { return "stub (no model)"; }

    @Override
    public void load() { loaded = true; t0 = System.currentTimeMillis(); }

    @Override
    public String complete(String prompt, int maxTokens) {
        return "{\"action\":\"give_up\",\"why\":\"stub engine: no model is loaded, so the planner stops instead of guessing\"}";
    }

    @Override
    public void close() { loaded = false; }

    @Override
    public boolean isLoaded() { return loaded; }

    @Override
    public long loadMillis() { return t0 == 0 ? 0 : System.currentTimeMillis() - t0; }

    @Override
    public double tokensPerSecond() { return 0; }

    @Override
    public int tokenCeiling() { return 2048; }
}
