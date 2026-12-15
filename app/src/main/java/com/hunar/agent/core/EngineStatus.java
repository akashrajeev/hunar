package com.hunar.agent.core;

/** One honest line about the model, always in one of five states. Never a raw exception. */
public final class EngineStatus {
    public static final String NOT_ATTACHED = "not attached";
    public static final String ATTACHED = "attached, not verified";
    public static final String VERIFIED = "verified";
    public static final String LOADED = "loaded";
    public static final String FAILED = "failed";

    public static String line(String state, String detail) {
        if (NOT_ATTACHED.equals(state)) {
            return "No model attached. Everything except the slow path works without one.";
        }
        if (ATTACHED.equals(state)) {
            return "Model attached" + (detail == null || detail.isEmpty() ? "." : " (" + detail + ").") + " Not verified yet.";
        }
        if (VERIFIED.equals(state)) {
            return "Model verified" + (detail == null || detail.isEmpty() ? "." : " (" + detail + ").") + " Ready to load.";
        }
        if (LOADED.equals(state)) {
            return "Model loaded" + (detail == null || detail.isEmpty() ? "." : " (" + detail + ").");
        }
        return "The model could not be used: " + (detail == null || detail.isEmpty() ? "unknown reason." : detail);
    }

    public static boolean usable(String state) {
        return VERIFIED.equals(state) || LOADED.equals(state);
    }
}
