package com.hunar.agent.android;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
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
        t.setLetterSpacing(0.08f);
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
        t.setLineSpacing(dp(c, 1.5f), 1f);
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
        t.setBackground(bg(c, fill, stroke, 7));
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
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setLetterSpacing(0.01f);
        t.setTypeface(Tokens.SANS_MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 56));
        t.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16));
        if (primary) {
            t.setTextColor(Tokens.ACCENT_TEXT);
            t.setBackground(bg(c, Tokens.ACCENT_FILL, 0, 12));
        } else {
            t.setTextColor(Tokens.NAVY);
            t.setBackground(bg(c, Tokens.SURFACE, Tokens.HAIRLINE_DARK, 12));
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

    public static LinearLayout card(Context c) {
        LinearLayout card = column(c);
        card.setBackground(bg(c, Tokens.SURFACE, Tokens.HAIRLINE, 16));
        pad(card, c, 15, 14, 15, 14);
        return card;
    }

    public static LinearLayout screenHeader(Context c, String title, String subtitle, Runnable back) {
        LinearLayout row = row(c);
        pad(row, c, 16, 9, 16, 9);
        if (back != null) {
            View arrow = icon(c, "back", Tokens.NAVY, 44, back, "Back");
            row.addView(arrow, lp(dp(c, 44), dp(c, 44)));
            View space = new View(c); row.addView(space, lp(dp(c, 8), 1));
        }
        LinearLayout titles = column(c);
        titles.addView(medium(c, title, 23, Tokens.NAVY));
        if (subtitle != null && !subtitle.isEmpty()) titles.addView(sans(c, subtitle, 12, Tokens.GRAY));
        row.addView(titles, weightLp(0, -2, 1));
        return row;
    }

    /** A small family of stroke icons drawn natively at density-independent sizes. */
    public static View icon(Context c, String name, int tint, int size, Runnable action, String description) {
        View v = new View(c) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float scale = Math.min(getWidth(), getHeight()) / (size <= 28 ? 28f : 44f);
                canvas.save();
                canvas.translate((getWidth()-24*scale)/2f, (getHeight()-24*scale)/2f);
                canvas.scale(scale, scale);
                p.setColor(tint); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.65f);
                p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
                switch (name) {
                    case "back": canvas.drawLine(16, 5, 9, 12, p); canvas.drawLine(9, 12, 16, 19, p); break;
                    case "arrow": canvas.drawLine(5,12,19,12,p); canvas.drawLine(14,7,19,12,p); canvas.drawLine(19,12,14,17,p); break;
                    case "send": canvas.drawLine(12,19,12,5,p); canvas.drawLine(6,11,12,5,p); canvas.drawLine(12,5,18,11,p); break;
                    case "chat": canvas.drawRoundRect(new RectF(3,4,21,17),4,4,p); canvas.drawLine(8,17,6,21,p); canvas.drawLine(6,21,13,17,p); break;
                    case "library": canvas.drawRoundRect(new RectF(4,4,10,20),1,1,p); canvas.drawRoundRect(new RectF(13,4,20,20),1,1,p); canvas.drawLine(7,8,7,16,p); break;
                    case "runs": canvas.drawCircle(12,12,8,p); canvas.drawLine(12,7,12,12,p); canvas.drawLine(12,12,16,14,p); break;
                    case "model": canvas.drawRoundRect(new RectF(6,6,18,18),2,2,p); canvas.drawRoundRect(new RectF(9,9,15,15),1,1,p); for(int i=8;i<=16;i+=4){canvas.drawLine(i,3,i,6,p);canvas.drawLine(i,18,i,21,p);canvas.drawLine(3,i,6,i,p);canvas.drawLine(18,i,21,i,p);} break;
                    case "route": canvas.drawCircle(7,6,2.5f,p); canvas.drawCircle(17,18,2.5f,p); Path route=new Path();route.moveTo(7,9);route.lineTo(7,13);route.quadTo(7,15,10,15);route.lineTo(14,15);route.quadTo(17,15,17,13);route.lineTo(17,8);canvas.drawPath(route,p);break;
                    case "order": canvas.drawRoundRect(new RectF(5,3,19,21),2,2,p); canvas.drawLine(8,8,16,8,p);canvas.drawLine(8,12,16,12,p);canvas.drawLine(8,16,13,16,p);break;
                    case "teach": canvas.drawCircle(12,12,8,p);canvas.drawLine(12,7,12,17,p);canvas.drawLine(7,12,17,12,p);break;
                    case "mic": canvas.drawRoundRect(new RectF(9,3,15,15),3,3,p);canvas.drawArc(new RectF(6,7,18,18),0,180,false,p);canvas.drawLine(12,18,12,21,p);canvas.drawLine(9,21,15,21,p);break;
                    case "attach": Path clip=new Path();clip.moveTo(8,15);clip.lineTo(15,8);clip.quadTo(18,5,20,8);clip.quadTo(21,10,19,12);clip.lineTo(11,20);clip.quadTo(7,23,4,19);clip.quadTo(2,16,5,13);clip.lineTo(14,4);canvas.drawPath(clip,p);break;
                    case "stop": canvas.drawRoundRect(new RectF(6,6,18,18),2,2,p);break;
                    default:canvas.drawCircle(12,12,8,p);break;
                }
                canvas.restore();
            }
        };
        v.setContentDescription(description);
        if (action != null) {
            v.setBackground(bg(c, Tokens.SURFACE, Tokens.HAIRLINE, 12));
            v.setOnClickListener(view -> action.run());
            v.setFocusable(true);
        }
        return v;
    }

    public static View navItem(Context c, String glyph, String title, boolean selected, Runnable action) {
        LinearLayout item = column(c);
        item.setGravity(Gravity.CENTER);
        int color = selected ? Tokens.ORANGE : Tokens.GRAY;
        item.addView(icon(c, glyph, color, 26, null, title), lp(dp(c, 28), dp(c, 28)));
        TextView label = medium(c, title, 10.5f, color);
        label.setGravity(Gravity.CENTER);
        item.addView(label);
        item.setBackground(bg(c, selected ? Tokens.SURFACE : Tokens.WHITE, 0, 12));
        item.setOnClickListener(v -> action.run());
        item.setContentDescription(title);
        return item;
    }
}
