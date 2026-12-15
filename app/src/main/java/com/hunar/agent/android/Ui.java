package com.hunar.agent.android;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small set of dense, hairline-driven view builders. No cards inside cards, no default Material purple. */
public final class Ui {
    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    public static int sp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics()));
    }

    /** Tracked small-caps label, the workhorse of this layout. */
    public static TextView label(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text.toUpperCase());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        t.setLetterSpacing(0.14f);
        t.setTextColor(Tokens.GRAY);
        t.setTypeface(Tokens.SANS_MEDIUM);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView mono(Context c, String text, float sizeSp, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setTypeface(Tokens.MONO);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView sans(Context c, String text, float sizeSp, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setTypeface(Tokens.SANS);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    public static TextView medium(Context c, String text, float sizeSp, int color) {
        TextView t = sans(c, text, sizeSp, color);
        t.setTypeface(Tokens.SANS_MEDIUM);
        return t;
    }

    public static View hairline(Context c) {
        return hairline(c, Tokens.HAIRLINE);
    }

    public static View hairline(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.6f))));
        return v;
    }

    public static View vspace(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, dp)));
        return v;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setMinimumHeight(dp(c, 44));
        return l;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static GradientDrawable bg(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (radiusDp > 0) d.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) d.setStroke(Math.max(1, dp(c, 0.8f)), stroke);
        return d;
    }

    /** Square-ish chip: 4dp radius, 1dp hairline. Used for tags, never for actions. */
    public static TextView chip(Context c, String text, int textColor, int fill, int stroke) {
        TextView t = mono(c, text, 10.5f, textColor);
        t.setBackground(bg(c, fill, stroke, 3));
        t.setPadding(dp(c, 7), dp(c, 3), dp(c, 7), dp(c, 3));
        return t;
    }

    public static View dot(Context c, int color) {
        View v = new View(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        v.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 7), dp(c, 7));
        lp.setMargins(0, 0, dp(c, 6), 0);
        v.setLayoutParams(lp);
        return v;
    }

    /** Tremor-facing action: 56dp tall, full width, clear edge. */
    public static TextView action(Context c, String text, boolean primary) {
        TextView t = new TextView(c);
        t.setText(text.toUpperCase());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        t.setLetterSpacing(0.10f);
        t.setTypeface(Tokens.SANS_MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 56));
        t.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16));
        if (primary) {
            t.setTextColor(Tokens.WHITE);
            t.setBackground(bg(c, Tokens.NAVY, 0, 6));
        } else {
            t.setTextColor(Tokens.NAVY);
            t.setBackground(bg(c, Tokens.WHITE, Tokens.HAIRLINE_DARK, 6));
        }
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    /** 140 ms fade plus an 8dp rise. Short and functional, no spring, no bounce, no scale. */
    public static void fadeRise(View v) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 8));
        v.animate().alpha(1f).translationY(0f).setDuration(140)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    public static void pad(View v, Context c, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams weightLp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static TextView value(Context c, String text) {
        TextView t = mono(c, text, 11.5f, Tokens.SLATE);
        t.setGravity(Gravity.END);
        return t;
    }

    /** One dense key/value line with a hairline under it. */
    public static LinearLayout kv(Context c, String key, String value, int valueColor) {
        LinearLayout r = row(c);
        r.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        TextView k = sans(c, key, 13f, Tokens.SLATE);
        r.addView(k, weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = mono(c, value, 11.5f, valueColor);
        v.setGravity(Gravity.END);
        r.addView(v);
        return r;
    }

    public static void setSelectable(View v) {
        TypedValue out = new TypedValue();
        v.setBackground(null);
        v.setFocusable(true);
    }
}
