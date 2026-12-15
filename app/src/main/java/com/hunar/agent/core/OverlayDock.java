package com.hunar.agent.core;

/**
 * Decides which half of the screen an overlay card should occupy so it never covers the field the
 * agent is working in. The product diagnoses keyboard occlusion, so the overlay must not cause it.
 */
public final class OverlayDock {
    public static final int TOP = 0;
    public static final int BOTTOM = 1;

    public final int side;
    public final int yOffset;
    public final boolean fits;

    private OverlayDock(int side, int yOffset, boolean fits) {
        this.side = side;
        this.yOffset = yOffset;
        this.fits = fits;
    }

    /**
     * @param screenH      usable height in px
     * @param targetTop    top of the field the agent is working in
     * @param targetBottom bottom of that field
     * @param cardH        height the card needs
     * @param margin       gap from the screen edge
     * @param reservedTop  height already taken at the top (status strip)
     */
    public static OverlayDock compute(int screenH, int targetTop, int targetBottom, int cardH, int margin, int reservedTop) {
        int freeAbove = Math.max(0, targetTop - reservedTop - margin);
        int freeBelow = Math.max(0, screenH - targetBottom - margin);
        boolean targetLow = (targetTop + targetBottom) / 2 > screenH / 2;
        boolean wantTop = targetLow; // dock to the half the target is not in
        boolean topFits = freeAbove >= cardH;
        boolean bottomFits = freeBelow >= cardH;
        int side;
        if (wantTop && topFits) side = TOP;
        else if (!wantTop && bottomFits) side = BOTTOM;
        else if (topFits && !bottomFits) side = TOP;
        else if (bottomFits && !topFits) side = BOTTOM;
        else side = freeAbove > freeBelow ? TOP : BOTTOM;
        boolean fits = side == TOP ? topFits : bottomFits;
        return new OverlayDock(side, margin, fits);
    }

    public String describe() {
        return (side == TOP ? "top" : "bottom") + (fits ? "" : " (clamped: neither half has room)");
    }
}
