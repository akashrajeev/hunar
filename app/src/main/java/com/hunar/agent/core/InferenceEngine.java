package com.hunar.agent.core;

/**
 * The model sits behind this. Nothing above it knows which runtime is loaded,
 * and the runner never calls it.
 */
public interface InferenceEngine {
    String name();

    /** Loads weights. Called only on the slow path. */
    void load() throws Exception;

    /** One completion, no streaming. Returns raw model text. */
    String complete(String prompt, int maxTokens) throws Exception;

    /** Frees the weights. Called the moment a guard is compiled. */
    void close();

    boolean isLoaded();

    long loadMillis();

    double tokensPerSecond();

    int tokenCeiling();
}
