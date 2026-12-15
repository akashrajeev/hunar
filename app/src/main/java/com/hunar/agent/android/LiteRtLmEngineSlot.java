package com.hunar.agent.android;

import com.hunar.agent.core.InferenceEngine;

/**
 * The slot the blueprint actually names: Qwen 3.5 4B Mixed INT4 through LiteRT-LM.
 * Left deliberately unwired. There is no off-the-shelf .litertlm artifact for this model, and
 * converting one is its own project. When that artifact exists, this class is the only thing
 * that changes: load() builds the Engine with Backend.GPU() and falls back to Backend.CPU(),
 * complete() runs one session and closes it, close() calls engine.close().
 */
public final class LiteRtLmEngineSlot implements InferenceEngine {
    public static final String REASON =
            "LiteRT-LM adapter is a slot: no .litertlm artifact for Qwen 3.5 4B exists yet. "
                    + "Convert the model first, then wire it here.";

    @Override
    public String name() { return "LiteRT-LM (not wired)"; }

    @Override
    public void load() {
        throw new UnsupportedOperationException(REASON);
    }

    @Override
    public String complete(String prompt, int maxTokens) {
        throw new UnsupportedOperationException(REASON);
    }

    @Override
    public void close() { }

    @Override
    public boolean isLoaded() { return false; }

    @Override
    public long loadMillis() { return 0; }

    @Override
    public double tokensPerSecond() { return 0; }

    @Override
    public int tokenCeiling() { return 2048; }
}
