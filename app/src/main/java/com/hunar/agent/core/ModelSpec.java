package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;

/**
 * What we know about the models this app can run, including the one fact that decides whether the
 * runtime will load them at all: the minimum llama.cpp build. The blueprint's model is a hybrid
 * (24 Gated DeltaNet layers plus 8 full-attention layers), which needs b12292 or newer.
 */
public final class ModelSpec {
    public static final String MIN_LLAMA_BUILD = "b12292";
    public static final String PINNED_LLAMA_BUILD = "b13151";
    public static final long KV_MB_PER_1K = 18;

    public final String id;
    public final String label;
    public final String quant;
    public final long sizeMb;
    public final boolean nativeNpu;
    public final String note;

    private ModelSpec(String id, String label, String quant, long sizeMb, boolean nativeNpu, String note) {
        this.id = id;
        this.label = label;
        this.quant = quant;
        this.sizeMb = sizeMb;
        this.nativeNpu = nativeNpu;
        this.note = note;
    }

    public static List<ModelSpec> registry() {
        List<ModelSpec> out = new ArrayList<ModelSpec>();
        out.add(new ModelSpec("qwen3.5-4b-q4km", "Qwen3.5 4B", "Q4_K_M", 2740, false,
                "Best default on CPU or GPU. On a Snapdragon NPU this falls back to the CPU."));
        out.add(new ModelSpec("qwen3.5-4b-q40", "Qwen3.5 4B", "Q4_0", 2580, true,
                "Smaller, and one of the few quants with a native Hexagon kernel. Pick this for NPU."));
        return out;
    }

    public static ModelSpec visionEncoder() {
        return new ModelSpec("qwen3.5-4b-mmproj", "Vision encoder", "mmproj", 670, false,
                "Required before an attached image can be read. Without it, images show in the thread but are not read.");
    }

    public static ModelSpec byQuant(String quant) {
        for (ModelSpec m : registry()) if (m.quant.equalsIgnoreCase(quant)) return m;
        return null;
    }

    /** Plain sentence for the settings screen when the chosen quant and backend disagree. */
    public static String backendNote(String quant, String backend) {
        if ("NPU".equalsIgnoreCase(backend)) {
            ModelSpec m = byQuant(quant);
            if (m != null && !m.nativeNpu) {
                return "This quant has no native NPU kernel, so the NPU would fall back to the CPU. Q4_0 is the one to pick for NPU.";
            }
        }
        return "";
    }
}
