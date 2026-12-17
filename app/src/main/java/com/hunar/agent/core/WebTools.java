package com.hunar.agent.core;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text half of the two web tools: one URL to search, a parser for DuckDuckGo's HTML results,
 * and an HTML-to-text stripper. Pure logic so the JVM harness checks it without a network; the
 * Android layer only adds the HTTP call.
 */
public final class WebTools {
    public static final int MAX_FETCH_CHARS = 3000;

    private WebTools() {}

    public static String searchUrl(String query) {
        return "https://html.duckduckgo.com/html/?q=" + encode(query == null ? "" : query.trim());
    }

    public static String liteSearchUrl(String query) {
        return "https://lite.duckduckgo.com/lite/?q=" + encode(query == null ? "" : query.trim());
    }

    /** A clean web page for the model: scripts, styles and chrome removed, capped to what fits context. */
    public static String toReadableText(String html, int maxChars) {
        if (html == null) return "";
        String s = html;
        s = Pattern.compile("(?is)<(script|style|noscript|svg|head|template)[^>]*>.*?</\\1>").matcher(s).replaceAll(" ");
        s = Pattern.compile("(?is)<!--.*?-->").matcher(s).replaceAll(" ");
        s = Pattern.compile("(?i)<(br|/p|/div|/li|/h[1-6]|/tr|/section|/article|/header|/footer|/nav)[^>]*>").matcher(s).replaceAll("\n");
        s = Pattern.compile("(?s)<[^>]+>").matcher(s).replaceAll(" ");
        s = decodeEntities(s);
        StringBuilder sb = new StringBuilder();
        boolean lastSpace = false;
        int newlines = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n') {
                if (newlines < 2) sb.append('\n');
                newlines++;
                lastSpace = true;
            } else if (Character.isWhitespace(c) || c == '\u00a0') {
                if (!lastSpace) sb.append(' ');
                lastSpace = true;
                newlines = 0;
            } else {
                sb.append(c);
                lastSpace = false;
                newlines = 0;
            }
        }
        String out = sb.toString().trim().replaceAll("(?m)^ +", "").replaceAll("\\n{3,}", "\n\n");
        int max = maxChars <= 0 ? MAX_FETCH_CHARS : maxChars;
        if (out.length() > max) out = out.substring(0, max).trim() + "\n...(page shortened)";
        return out;
    }

    /** [{title, url, snippet}] from DuckDuckGo's HTML or lite HTML, at most max entries. */
    public static List<String[]> parseSearchResults(String html, int max) {
        List<String[]> out = new ArrayList<String[]>();
        if (html == null || html.trim().isEmpty()) return out;
        List<String> snippets = snippets(html);
        Pattern a = Pattern.compile("(?is)<a\\b([^>]*)>(.*?)</a>");
        Matcher m = a.matcher(html);
        int idx = 0;
        while (m.find() && out.size() < max) {
            String attrs = m.group(1);
            String cls = attr(attrs, "class");
            if (cls == null || !(cls.contains("result__a") || cls.contains("result-link"))) continue;
            String href = attr(attrs, "href");
            String url = cleanResultUrl(href);
            String title = stripTags(decodeEntities(m.group(2)));
            if (title.isEmpty() || url.isEmpty()) continue;
            String snippet = idx < snippets.size() ? snippets.get(idx) : "";
            idx++;
            out.add(new String[]{title, url, snippet});
        }
        return out;
    }

    public static String formatResults(List<String[]> results) {
        if (results == null || results.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < results.size(); i++) {
            String[] r = results.get(i);
            sb.append(i + 1).append(". ").append(r[0]).append('\n').append(r[1]).append('\n');
            if (r.length > 2 && r[2] != null && !r[2].isEmpty()) sb.append(r[2]).append('\n');
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    static List<String> snippets(String html) {
        List<String> out = new ArrayList<String>();
        Pattern p = Pattern.compile("(?is)<(a|td|span)\\b([^>]*)>(.*?)</\\1>");
        Matcher m = p.matcher(html);
        while (m.find()) {
            String cls = attr(m.group(2), "class");
            if (cls == null) continue;
            if (!(cls.contains("result__snippet") || cls.contains("result-snippet") || cls.contains("result__body"))) continue;
            String text = stripTags(decodeEntities(m.group(3)));
            if (!text.isEmpty()) out.add(text);
        }
        return out;
    }

    static String attr(String attrs, String name) {
        if (attrs == null) return null;
        Matcher m = Pattern.compile("(?i)\\b" + Pattern.quote(name) + "\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").matcher(attrs);
        if (!m.find()) return null;
        String v = m.group(2) != null ? m.group(2) : (m.group(3) != null ? m.group(3) : m.group(4));
        return decodeEntities(v);
    }

    static String cleanResultUrl(String href) {
        if (href == null) return "";
        String h = href.trim();
        if (h.startsWith("//")) h = "https:" + h;
        int u = h.indexOf("uddg=");
        if (u >= 0) {
            String enc = h.substring(u + 5);
            int amp = enc.indexOf('&');
            if (amp >= 0) enc = enc.substring(0, amp);
            try {
                return URLDecoder.decode(enc, "UTF-8");
            } catch (UnsupportedEncodingException | IllegalArgumentException e) {
                return enc;
            }
        }
        return h;
    }

    public static String stripTags(String s) {
        if (s == null) return "";
        return Pattern.compile("(?s)<[^>]+>").matcher(s).replaceAll(" ").replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }

    public static String decodeEntities(String s) {
        if (s == null) return "";
        String t = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&#x27;", "'").replace("&nbsp;", " ").replace("&hellip;", "...")
                .replace("&mdash;", "\u2014").replace("&ndash;", "\u2013");
        Matcher m = Pattern.compile("&#(\\d+);").matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            try {
                int cp = Integer.parseInt(m.group(1));
                if (cp > 0 && cp < 0x30000) m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
            } catch (NumberFormatException ignored) {
                // leave the entity as it was
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String encode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }
}
