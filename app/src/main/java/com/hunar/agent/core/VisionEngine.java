package com.hunar.agent.core;

/**
 * The vision slot. An attached image is trivial; reading it needs a vision-capable on-device model
 * and the blueprint's 4B is text only. So the interface exists, the turn carries the image, and the
 * slot reports why it cannot answer instead of pretending.
 */
public interface VisionEngine {
    String name();

    boolean available();

    /** Why the slot cannot answer, in words that can be shown to the user. */
    String unavailableReason();

    /** One description for one image, when a vision model is wired. */
    String describe(byte[] imageBytes, String question) throws Exception;
}
