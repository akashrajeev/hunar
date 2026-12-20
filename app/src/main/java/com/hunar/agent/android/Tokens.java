package com.hunar.agent.android;

import android.graphics.Color;
import android.graphics.Typeface;

/** The deck's design tokens, as code. Navy, burnt orange, ice, sand, slate, cool gray. */
public final class Tokens {
    public static boolean dark;
    public static int NAVY = Color.parseColor("#0B2C4A");
    public static int NAVY_SOFT = Color.parseColor("#1B3F60");
    public static int ORANGE = Color.parseColor("#E06620");
    public static int ORANGE_DARK = Color.parseColor("#B44E14");
    public static int ICE = Color.parseColor("#EEF5FA");
    public static int SAND = Color.parseColor("#FDF3E7");
    public static int SLATE = Color.parseColor("#1E293B");
    public static int GRAY = Color.parseColor("#64748B");
    public static int WHITE = Color.parseColor("#FFFFFF");
    public static int HAIRLINE = Color.parseColor("#DCE4EC");
    public static int HAIRLINE_DARK = Color.parseColor("#C3D0DC");
    public static int GREEN = Color.parseColor("#2E7D5B");
    public static int RED = Color.parseColor("#B23A2E");
    public static int MONO_GUTTER = Color.parseColor("#F4F8FB");
    public static int DANGER_TINT = Color.parseColor("#FBEDE9");
    public static int SURFACE = Color.parseColor("#F6F8FA");
    public static int ACCENT_FILL = Color.parseColor("#B44E14");
    public static int ACCENT_TEXT = Color.WHITE;

    public static final Typeface SANS = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface SANS_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface MONO = Typeface.MONOSPACE;

    /**
     * One table, two value sets. Dark is derived from the same hues rather than inverted:
     * a deep blue-black canvas, a lifted card surface, near-white body text, muted captions,
     * and the burnt orange brightened one step so it clears contrast on a dark surface.
     */
    public static void apply(boolean isDark) {
        dark = isDark;
        if (isDark) {
            NAVY = Color.parseColor("#EEF5FA");        // ink on dark
            NAVY_SOFT = Color.parseColor("#CFE0EF");
            ORANGE = Color.parseColor("#F5823C");      // brightened brand accent
            ORANGE_DARK = Color.parseColor("#F5823C");
            ICE = Color.parseColor("#142430");         // cool fill
            SAND = Color.parseColor("#27251F");        // warm accent surface
            SLATE = Color.parseColor("#E8EEF4");       // near-white body
            GRAY = Color.parseColor("#93A4B4");        // muted captions
            WHITE = Color.parseColor("#0C1721");       // canvas
            HAIRLINE = Color.parseColor("#283B4A");
            HAIRLINE_DARK = Color.parseColor("#2C4457");
            GREEN = Color.parseColor("#4FBF92");
            RED = Color.parseColor("#E87364");
            MONO_GUTTER = Color.parseColor("#101F2B");
            DANGER_TINT = Color.parseColor("#33211F");
            SURFACE = Color.parseColor("#101E29");
            ACCENT_FILL = Color.parseColor("#F5823C");
            ACCENT_TEXT = Color.parseColor("#15202B");
        } else {
            NAVY = Color.parseColor("#0B2C4A");
            NAVY_SOFT = Color.parseColor("#1B3F60");
            ORANGE = Color.parseColor("#E06620");
            ORANGE_DARK = Color.parseColor("#B44E14");
            ICE = Color.parseColor("#EEF5FA");
            SAND = Color.parseColor("#FDF3E7");
            SLATE = Color.parseColor("#1E293B");
            GRAY = Color.parseColor("#64748B");
            WHITE = Color.parseColor("#FFFFFF");
            HAIRLINE = Color.parseColor("#DCE4EC");
            HAIRLINE_DARK = Color.parseColor("#C3D0DC");
            GREEN = Color.parseColor("#2E7D5B");
            RED = Color.parseColor("#B23A2E");
            MONO_GUTTER = Color.parseColor("#F4F8FB");
            DANGER_TINT = Color.parseColor("#FBEDE9");
            SURFACE = Color.parseColor("#F4F7FA");
            ACCENT_FILL = Color.parseColor("#B44E14");
            ACCENT_TEXT = Color.WHITE;
        }
    }

    public static void applyFor(android.content.Context c) {
        boolean night = (c.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        apply(night);
    }

    private Tokens() {}
}
