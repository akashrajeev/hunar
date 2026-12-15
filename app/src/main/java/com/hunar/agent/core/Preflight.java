package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;

/** Device checks before the slow path is even offered. Plain sentences, never an exception. */
public final class Preflight {
    public static final class Check {
        public final String name;
        public final boolean ok;
        public final boolean blocking;
        public final String say;

        Check(String name, boolean ok, boolean blocking, String say) {
            this.name = name;
            this.ok = ok;
            this.blocking = blocking;
            this.say = say;
        }
    }

    public static final long HEADROOM_BYTES = 400L * 1024 * 1024;
    public static final long HEADROOM_RAM_MB = 700;

    private Preflight() {}

    public static List<Check> modelChecks(String abi, long freeBytes, long modelBytes, long freeRamMb, long estimatedRamMb) {
        List<Check> out = new ArrayList<Check>();
        boolean arm64 = abi != null && abi.contains("arm64");
        out.add(new Check("arm64", arm64, true,
                arm64 ? "This phone runs 64-bit ARM, so the engine can load."
                        : "This phone is not 64-bit ARM, so the model cannot run here. Everything except the slow path still works."));
        boolean space = freeBytes >= modelBytes + HEADROOM_BYTES;
        out.add(new Check("storage", space, true,
                space ? "There is room for the model and some headroom."
                        : "I need about " + gb(modelBytes + HEADROOM_BYTES) + " GB free for the model, and there is "
                        + gb(freeBytes) + " GB. Everything except the slow path still works."));
        boolean ram = estimatedRamMb <= 0 || freeRamMb >= estimatedRamMb + HEADROOM_RAM_MB;
        out.add(new Check("memory", ram, false,
                ram ? "There is enough memory for the model alongside the app."
                        : "Memory looks tight for the model right now. Closing a few apps should be enough."));
        return out;
    }

    public static String gb(long bytes) {
        return String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024 * 1024));
    }

    public static boolean blocked(List<Check> checks) {
        for (Check c : checks) if (c.blocking && !c.ok) return true;
        return false;
    }

    public static String summary(List<Check> checks) {
        for (Check c : checks) if (!c.ok) return c.say;
        return "Everything the model needs is in place.";
    }
}
