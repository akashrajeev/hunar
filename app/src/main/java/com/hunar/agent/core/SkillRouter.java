package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Picks the job a sentence is asking for, out of the skills already on the phone.
 *
 * It reads the phrases a skill declares and the words in its title, and it refuses rather than
 * guesses: a sentence that fits two jobs equally, or none of them, comes back as no match with a
 * reason a person can hear. Nothing here calls a model.
 */
public final class SkillRouter {

    /** What the router needs to know about one skill. */
    public static final class Candidate {
        public String id = "";
        public String title = "";
        public String appLabel = "";
        public final List<String> phrases = new ArrayList<String>();

        public Candidate() {}

        public static Candidate of(String id, String title, String appLabel, List<Object> phrases) {
            Candidate c = new Candidate();
            c.id = id == null ? "" : id;
            c.title = title == null ? "" : title;
            c.appLabel = appLabel == null ? "" : appLabel;
            if (phrases != null) for (Object p : phrases) if (p != null) c.phrases.add(String.valueOf(p));
            return c;
        }
    }

    public static final class Match {
        public Candidate skill;
        public int score;
        public String why = "";
        /** A close second means we say so instead of picking one. */
        public Candidate runnerUp;
        public int runnerUpScore;

        /** True only when one job clearly wins: a tie or a weak partial match is never picked. */
        public boolean confident() {
            // A single shared word ("search" in "search the web" vs "Search the inbox") scores 20;
            // only a full phrase (100+) or every meaningful word (60+) is a real match.
            return skill != null && score >= 50 && (runnerUpScore == 0 || score - runnerUpScore >= 20);
        }
    }

    private static final Set<String> STOP = new LinkedHashSet<String>();
    static {
        String[] s = {"a", "an", "the", "to", "my", "in", "on", "of", "for", "and", "then", "please",
                "me", "it", "this", "that", "is", "at", "with", "up", "do", "i"};
        for (String w : s) STOP.add(w);
    }

    private SkillRouter() {}

    public static Match route(String said, List<Candidate> candidates) {
        Match m = new Match();
        String words = normalise(said);
        if (words.isEmpty() || candidates == null || candidates.isEmpty()) return m;
        int best = 0, second = 0;
        Candidate bestC = null, secondC = null;
        String bestWhy = "";
        for (Candidate c : candidates) {
            int score = score(words, c, null);
            String why = whyFor(words, c);
            if (score > best) {
                second = best; secondC = bestC;
                best = score; bestC = c; bestWhy = why;
            } else if (score > second) {
                second = score; secondC = c;
            }
        }
        m.score = best;
        m.runnerUpScore = second;
        m.runnerUp = secondC;
        m.skill = bestC;
        m.why = bestWhy;
        return m;
    }

    /** 0 means nothing recognisable. Higher is a better fit. */
    static int score(String words, Candidate c, StringBuilder out) {
        int best = 0;
        for (String p : c.phrases) {
            int s = phraseScore(words, normalise(p));
            if (s > best) best = s;
        }
        int title = phraseScore(words, normalise(c.title));
        if (title > 0) best = Math.max(best, title - 10);
        String app = normalise(c.appLabel);
        if (!app.isEmpty() && words.contains(app) && best > 0) best += 10;
        return best;
    }

    static String whyFor(String words, Candidate c) {
        for (String p : c.phrases) {
            String n = normalise(p);
            if (!n.isEmpty() && containsPhrase(words, n)) return "you said \"" + p.trim() + "\"";
        }
        return "the words in \"" + c.title + "\"";
    }

    static int phraseScore(String words, String phrase) {
        if (phrase.isEmpty()) return 0;
        if (containsPhrase(words, phrase)) return 100 + phrase.length();
        List<String> wanted = tokens(phrase);
        if (wanted.isEmpty()) return 0;
        int hit = 0;
        for (String w : wanted) if (containsWord(words, w)) hit++;
        if (hit == 0) return 0;
        if (hit == wanted.size()) return 60 + hit * 5;
        if (hit == 1 && wanted.size() > 2) return 0;
        return 20 * hit / wanted.size() + 10;
    }

    static boolean containsPhrase(String hay, String needle) {
        return (" " + hay + " ").contains(" " + needle + " ");
    }

    static boolean containsWord(String hay, String word) {
        if (word.length() < 3) return false;
        for (String w : hay.split(" ")) {
            if (w.equals(word)) return true;
            // plural and verb endings: alarms / alarm, searches / search
            if (w.length() > 3 && word.length() > 3 && (w.startsWith(word) || word.startsWith(w))) return true;
        }
        return false;
    }

    static List<String> tokens(String s) {
        List<String> out = new ArrayList<String>();
        for (String w : s.split(" ")) {
            if (w.length() < 2) continue;
            if (STOP.contains(w)) continue;
            out.add(w);
        }
        return out;
    }

    public static String normalise(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        String lower = s.toLowerCase();
        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) sb.append(ch);
            else sb.append(' ');
        }
        String out = sb.toString().trim();
        while (out.contains("  ")) out = out.replace("  ", " ");
        return out;
    }
}
