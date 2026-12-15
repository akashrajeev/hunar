package com.hunar.agent.core;

/** Default implementation: present, honest, and empty until a vision model is wired. */
public final class VisionSlot implements VisionEngine {
    public static final String REASON =
            "No vision model in this build. The on-device 4B is text only, so an attached image is shown "
                    + "in the thread but not read. Screen text still works through the accessibility tree.";

    @Override
    public String name() { return "vision (not wired)"; }

    @Override
    public boolean available() { return false; }

    @Override
    public String unavailableReason() { return REASON; }

    @Override
    public String describe(byte[] imageBytes, String question) {
        throw new UnsupportedOperationException(REASON);
    }
}
