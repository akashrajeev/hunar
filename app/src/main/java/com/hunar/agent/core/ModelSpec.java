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

    /** Where every pinned file comes from. One host, one repository, so a pin is one line. */
    public static final String SOURCE = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/";

    public final String id;
    public final String label;
    public final String quant;
    public final long sizeMb;
    public final boolean nativeNpu;
    public final String note;
    /** The exact file this build is pinned to. Empty means we do not offer it for download. */
    public final String file;
    public final String sha256;
    public final long sizeBytes;

    private ModelSpec(String id, String label, String quant, long sizeMb, boolean nativeNpu, String note,
                      String file, String sha256, long sizeBytes) {
        this.id = id;
        this.label = label;
        this.quant = quant;
        this.sizeMb = sizeMb;
        this.nativeNpu = nativeNpu;
        this.note = note;
        this.file = file;
        this.sha256 = sha256;
        this.sizeBytes = sizeBytes;
    }

    public String url() { return file.isEmpty() ? "" : SOURCE + file; }

    public boolean pinned() { return !file.isEmpty() && !sha256.isEmpty() && sizeBytes > 0; }

    /** "2.41 GB", for a button that has to say what it will cost before it starts. */
    public String sizeLabel() {
        double gb = sizeBytes / (1024.0 * 1024.0 * 1024.0);
        return String.format(java.util.Locale.US, "%.2f GB", gb);
    }

    public static List<ModelSpec> registry() {
        List<ModelSpec> out = new ArrayList<ModelSpec>();
        out.add(new ModelSpec("qwen3.5-4b-q40", "Qwen3.5 4B", "Q4_0", 2580, true,
                "Smaller, and one of the few quants with a native Hexagon kernel. Pick this for NPU.",
                "Qwen3.5-4B-Q4_0.gguf",
                "298fcb5fe7a77ccc79745ae24751560c5ac56874caff4bb39b1f2055bd72b8bb",
                2583221408L));
        out.add(new ModelSpec("qwen3.5-4b-q4km", "Qwen3.5 4B", "Q4_K_M", 2740, false,
                "Best default on CPU or GPU. On a Snapdragon NPU this falls back to the CPU.",
                "Qwen3.5-4B-Q4_K_M.gguf",
                "00fe7986ff5f6b463e62455821146049db6f9313603938a70800d1fb69ef11a4",
                2740937888L));
        return out;
    }

    public static ModelSpec visionEncoder() {
        return new ModelSpec("qwen3.5-4b-mmproj", "Vision encoder", "mmproj", 670, false,
                "Required before an attached image can be read. Without it, images show in the thread but are not read.",
                "mmproj-BF16.gguf",
                "302b92d565080b9cc0281186979ae75a7429ec23d14f6f7607a035539b21f3a6",
                675569344L);
    }

    /** The one this build downloads by default: the NPU-friendly quant. */
    public static ModelSpec primary() { return registry().get(0); }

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
