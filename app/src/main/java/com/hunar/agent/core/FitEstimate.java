package com.hunar.agent.core;

/** Whether the chosen settings fit the phone that is actually in the user's hand. */
public final class FitEstimate {
    public final boolean fits;
    public final long needMb;
    public final String say;

    private FitEstimate(boolean fits, long needMb, String say) {
        this.fits = fits;
        this.needMb = needMb;
        this.say = say;
    }

    /**
     * @param kvMbPer1k a per-model estimate of KV cost, kept in the ModelSpec rather than guessed here
     */
    public static FitEstimate compute(long modelMb, long mmprojMb, int contextTokens, long kvMbPer1k,
                                      long freeRamMb, long headroomMb) {
        long kv = Math.round((contextTokens / 1000.0) * kvMbPer1k);
        long need = modelMb + mmprojMb + kv + headroomMb;
        boolean fits = freeRamMb >= need;
        if (fits) {
            return new FitEstimate(true, need, "These settings need about " + gb(need) + " GB and this phone has "
                    + gb(freeRamMb) + " GB free.");
        }
        return new FitEstimate(false, need, "These settings need about " + gb(need) + " GB and this phone has only "
                + gb(freeRamMb) + " GB free. Lower the context size or close a few apps.");
    }

    static String gb(long mb) {
        return String.format(java.util.Locale.US, "%.1f", mb / 1024.0);
    }
}
