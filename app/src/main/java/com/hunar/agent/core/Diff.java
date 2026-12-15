package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;

/** Plain line diff for the v1 -> v2 skill view. */
public final class Diff {
    public static final class Line {
        public final char op; // ' ', '+', '-'
        public final String text;
        public final int aLine;
        public final int bLine;

        Line(char op, String text, int aLine, int bLine) {
            this.op = op;
            this.text = text;
            this.aLine = aLine;
            this.bLine = bLine;
        }
    }

    private Diff() {}

    public static List<Line> lines(String a, String b) {
        String[] la = a == null ? new String[0] : a.split("\n", -1);
        String[] lb = b == null ? new String[0] : b.split("\n", -1);
        int n = la.length, m = lb.length;
        int[][] dp = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                dp[i][j] = la[i].equals(lb[j]) ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
            }
        }
        List<Line> out = new ArrayList<Line>();
        int i = 0, j = 0;
        while (i < n && j < m) {
            if (la[i].equals(lb[j])) { out.add(new Line(' ', la[i], i + 1, j + 1)); i++; j++; }
            else if (dp[i + 1][j] >= dp[i][j + 1]) { out.add(new Line('-', la[i], i + 1, 0)); i++; }
            else { out.add(new Line('+', lb[j], 0, j + 1)); j++; }
        }
        while (i < n) { out.add(new Line('-', la[i], i + 1, 0)); i++; }
        while (j < m) { out.add(new Line('+', lb[j], 0, j + 1)); j++; }
        return out;
    }

    public static int added(List<Line> d) {
        int c = 0;
        for (Line l : d) if (l.op == '+') c++;
        return c;
    }

    public static int removed(List<Line> d) {
        int c = 0;
        for (Line l : d) if (l.op == '-') c++;
        return c;
    }
}
