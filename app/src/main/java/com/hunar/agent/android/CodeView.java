package com.hunar.agent.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * A real file view: line numbers in a tinted gutter, monospace body, light YAML/JSON colouring,
 * and diff rows painted with a tinted band. Draws itself, so long files scroll cheaply.
 */
public final class CodeView extends View {
    private final List<String> lines = new ArrayList<String>();
    private final List<Character> ops = new ArrayList<Character>();
    private final TextPaint body = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint gutter = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint();
    private final Paint gutterBg = new Paint();
    private final Paint rule = new Paint();
    private float lineHeight;
    private int gutterWidth;
    private boolean diffMode;
    private final int padH;
    private final int padV;

    public CodeView(Context c) {
        super(c);
        padH = Ui.dp(c, 10);
        padV = Ui.dp(c, 10);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(Ui.sp(c, 11f));
        body.setColor(Tokens.SLATE);
        gutter.setTypeface(Typeface.MONOSPACE);
        gutter.setTextSize(Ui.sp(c, 10f));
        gutter.setColor(Tokens.GRAY);
        gutter.setTextAlign(Paint.Align.RIGHT);
        band.setColor(Tokens.SAND);
        gutterBg.setColor(Tokens.MONO_GUTTER);
        rule.setColor(Tokens.HAIRLINE);
        rule.setStrokeWidth(Math.max(1, Ui.dp(c, 0.6f)));
        lineHeight = body.getFontSpacing() + Ui.dp(c, 2);
        setBackgroundColor(Tokens.WHITE);
    }

    public void setText(String text) {
        lines.clear();
        ops.clear();
        if (text != null) {
            String[] parts = text.split("\n", -1);
            for (String p : parts) {
                lines.add(p);
                ops.add(Character.valueOf(' '));
            }
        }
        requestLayout();
        invalidate();
    }

    public void setDiff(List<String> texts, List<Character> opList) {
        lines.clear();
        ops.clear();
        for (int i = 0; i < texts.size(); i++) {
            lines.add(texts.get(i));
            ops.add(opList.get(i));
        }
        diffMode = true;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) width = Ui.dp(getContext(), 360);
        int digits = String.valueOf(Math.max(1, lines.size())).length();
        gutterWidth = padH + (int) Math.ceil(gutter.measureText(repeat('8', digits))) + Ui.dp(getContext(), 8);
        int rows = 0;
        for (int i = 0; i < lines.size(); i++) rows += wrapCount(lines.get(i), width - gutterWidth - padH);
        int h = padV * 2 + Math.round(rows * lineHeight);
        if (MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY) h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(width, Math.max(h, Ui.dp(getContext(), 24)));
    }

    private int wrapCount(String line, int avail) {
        if (line == null || line.isEmpty()) return 1;
        float w = body.measureText(line);
        int n = (int) Math.ceil(w / Math.max(1, avail));
        return Math.max(1, n);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        canvas.drawRect(0, 0, gutterWidth, getHeight(), gutterBg);
        canvas.drawLine(gutterWidth, 0, gutterWidth, getHeight(), rule);
        float y = padV + body.getTextSize();
        int textX = gutterWidth + padH;
        int avail = w - textX - padH;
        for (int i = 0; i < lines.size(); i++) {
            char op = ops.get(i);
            String line = lines.get(i);
            int rows = wrapCount(line, avail);
            if (diffMode && op != ' ') {
                band.setColor(op == '+' ? 0xFFEAF4EC : 0xFFFBEDEA);
                canvas.drawRect(gutterWidth, y - body.getTextSize() - Ui.dp(getContext(), 2), w, y + lineHeight * (rows - 1) + Ui.dp(getContext(), 4), band);
            }
            if (!diffMode) {
                canvas.drawText(String.valueOf(i + 1), gutterWidth - Ui.dp(getContext(), 6), y, gutter);
            } else if (op != ' ') {
                gutter.setColor(op == '+' ? Tokens.GREEN : Tokens.RED);
                canvas.drawText(String.valueOf(op), gutterWidth - Ui.dp(getContext(), 6), y, gutter);
                gutter.setColor(Tokens.GRAY);
            } else {
                canvas.drawText(String.valueOf(i + 1), gutterWidth - Ui.dp(getContext(), 6), y, gutter);
            }
            int start = 0;
            while (start < line.length()) {
                int take = charsThatFit(line, start, avail);
                String chunk = line.substring(start, Math.min(line.length(), start + take));
                drawTokens(canvas, chunk, textX, y);
                y += lineHeight;
                start += take;
                if (take <= 0) break;
            }
            if (line.isEmpty()) y += lineHeight;
        }
    }

    private int charsThatFit(String line, int start, int avail) {
        float used = 0;
        for (int i = start; i < line.length(); i++) {
            used += body.measureText(line, i, i + 1);
            if (used > avail) return Math.max(1, i - start);
        }
        return line.length() - start;
    }

    /** Tiny tokeniser: keys, strings, numbers, comments, bullets, {{slots}}. */
    private void drawTokens(Canvas canvas, String s, float x, float y) {
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            int color = Tokens.SLATE;
            int start = i;
            if (c == '#') {
                color = Tokens.GRAY;
                i = s.length();
            } else if (c == '"' || c == '\'') {
                int j = s.indexOf(c, i + 1);
                i = j < 0 ? s.length() : j + 1;
                color = Tokens.GREEN;
            } else if (c == '{' && s.startsWith("{{", i)) {
                int j = s.indexOf("}}", i);
                i = j < 0 ? s.length() : j + 2;
                color = Tokens.ORANGE;
            } else if (Character.isDigit(c) || (c == '-' && i + 1 < s.length() && Character.isDigit(s.charAt(i + 1)))) {
                i++;
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
                color = Tokens.ORANGE_DARK;
            } else if (Character.isLetter(c)) {
                i++;
                while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
                String word = s.substring(start, i);
                if (isKey(s, i)) color = Tokens.NAVY;
                else if (word.equals("true") || word.equals("false") || word.equals("null")) color = Tokens.ORANGE_DARK;
            } else {
                i++;
                if (c == '-' || c == ':') color = Tokens.NAVY_SOFT;
            }
            body.setColor(color);
            canvas.drawText(s.substring(start, i), x, y, body);
            x += body.measureText(s, start, i);
        }
    }

    private static boolean isKey(String s, int afterWord) {
        int i = afterWord;
        while (i < s.length() && s.charAt(i) == ' ') i++;
        return i < s.length() && s.charAt(i) == ':';
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}
