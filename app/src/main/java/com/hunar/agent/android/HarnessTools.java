package com.hunar.agent.android;

import android.content.Context;
import android.util.Log;

import com.hunar.agent.core.HarnessLoop;
import com.hunar.agent.core.SkillDoc;
import com.hunar.agent.core.ToolRegistry;
import com.hunar.agent.core.ToolResult;
import com.hunar.agent.core.ToolSpec;
import com.hunar.agent.core.WebTools;
import com.hunar.agent.core.Y;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Android side of the harness tools. Each one is registered with its exact network policy:
 * web_search and web_fetch read the network (NET: FETCH); everything else stays on the phone.
 */
public final class HarnessTools {
    private static final String TAG = "HunarTools";
    private static final String UA = "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36";

    private HarnessTools() {}

    public static ToolRegistry build(final Context ctx, final Agent agent) {
        ToolRegistry reg = new ToolRegistry();

        reg.register(new ToolSpec("answer_user", "Answer the user directly: chat, explanation, summary, or follow-up.",
                ToolSpec.NET_NONE, "{\"answer\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                return ToolResult.of(Y.str(args, "answer", Y.str(args, "text", "")));
            }
        });

        reg.register(new ToolSpec("write_code", "Write complete runnable code. It is shown with a copy button and saved to files/workspace.",
                ToolSpec.NET_NONE, "{\"language\":\"python\",\"filename\":\"csv_average.py\",\"code\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String code = HarnessLoop.stripFence(Y.str(args, "code", ""));
                String lang = Y.str(args, "language", Y.str(args, "lang", "text")).trim().toLowerCase(Locale.US);
                String name = safeName(Y.str(args, "filename", ""), lang);
                String say = "Here is the " + (lang.isEmpty() ? "code" : lang) + " code, saved to workspace/" + name + ".";
                if (code.trim().isEmpty()) return ToolResult.failed("write_code was called without any code.");
                try {
                    File dir = new File(ctx.getFilesDir(), "workspace");
                    dir.mkdirs();
                    File out = new File(dir, name);
                    FileOutputStream fos = new FileOutputStream(out, false);
                    fos.write(code.getBytes("UTF-8"));
                    fos.close();
                } catch (Exception e) {
                    ToolResult r = new ToolResult();
                    r.ok = true;
                    r.code = code;
                    r.language = lang;
                    r.filename = name;
                    r.output = code;
                    r.preview = "Could not save to workspace; showing code (" + code.length() + " chars)";
                    r.say = "Here is the code. I could not save it to the workspace: " + e.getMessage();
                    return r;
                }
                ToolResult r = new ToolResult();
                r.ok = true;
                r.code = code;
                r.language = lang;
                r.filename = name;
                int lines = code.split("\n", -1).length;
                r.output = "Saved workspace/" + name + " (" + lines + " lines, " + code.length() + " chars).";
                r.preview = "Saved workspace/" + name + " - " + lines + " lines";
                r.say = say;
                return r;
            }
        });

        reg.register(new ToolSpec("web_search", "Search the live web with DuckDuckGo and return the top 5 results.",
                ToolSpec.NET_FETCH, "{\"query\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String q = Y.str(args, "query", Y.str(args, "q", "")).trim();
                if (q.isEmpty()) return ToolResult.failed("web_search needs a query.");
                String html;
                try {
                    html = httpGet(WebTools.searchUrl(q));
                } catch (Exception e) {
                    return ToolResult.failed(noNet(e));
                }
                List<String[]> results = WebTools.parseSearchResults(html, 5);
                if (results.isEmpty()) {
                    try {
                        html = httpGet(WebTools.liteSearchUrl(q));
                        results = WebTools.parseSearchResults(html, 5);
                    } catch (Exception e) {
                        return ToolResult.failed(noNet(e));
                    }
                }
                if (results.isEmpty()) return ToolResult.failed("The search returned no readable results for \"" + q + "\".");
                ToolResult r = ToolResult.of("Search results for \"" + q + "\":\n" + WebTools.formatResults(results));
                r.preview = results.size() + " results for \"" + q + "\" - top: " + results.get(0)[0] + " (" + results.get(0)[1] + ")";
                return r;
            }
        });

        reg.register(new ToolSpec("web_fetch", "Fetch a web page and return its readable text (up to 3000 characters).",
                ToolSpec.NET_FETCH, "{\"url\":\"https://...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String url = Y.str(args, "url", Y.str(args, "value", "")).trim();
                if (url.isEmpty()) return ToolResult.failed("web_fetch needs a url.");
                if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
                String html;
                try {
                    html = httpGet(url);
                } catch (Exception e) {
                    return ToolResult.failed(noNet(e));
                }
                String text = WebTools.toReadableText(html, WebTools.MAX_FETCH_CHARS);
                if (text.trim().isEmpty()) return ToolResult.failed("That page had no readable text.");
                ToolResult r = ToolResult.of("Text from " + url + ":\n" + text);
                r.preview = url + " - " + text.length() + " chars: " + text.substring(0, Math.min(120, text.length()));
                return r;
            }
        });

        reg.register(new ToolSpec("memory_read", "Read the frozen facts saved about the user (USER.txt).",
                ToolSpec.NET_NONE, "{}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String m = agent.repo.userMemory();
                if (m == null || m.trim().isEmpty()) return ToolResult.of("No user memory is saved yet.");
                return ToolResult.of(m);
            }
        });

        reg.register(new ToolSpec("memory_add", "Save a user-approved fact to USER.txt (bounded to about 2000 characters).",
                ToolSpec.NET_NONE, "{\"fact\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String fact = Y.str(args, "fact", Y.str(args, "text", "")).trim();
                if (fact.isEmpty()) return ToolResult.failed("memory_add needs a fact.");
                agent.repo.appendUserFact(fact);
                return ToolResult.of("Saved to USER.txt: " + fact + " (" + agent.repo.userMemory().length() + " chars now)");
            }
        });

        reg.register(new ToolSpec("skill_list", "List the saved skills on this phone.",
                ToolSpec.NET_NONE, "{}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                StringBuilder sb = new StringBuilder();
                for (Map<String, Object> h : agent.repo.index()) {
                    sb.append(Y.str(h, "skill_id", "")).append(" | ").append(Y.str(h, "title", ""))
                            .append(" | ").append(Y.str(h, "app_label", ""))
                            .append(" | v").append(Y.i(h, "version", 1))
                            .append(" | guards ").append(Y.i(h, "guards", 0)).append('\n');
                }
                if (sb.length() == 0) return ToolResult.of("No skills are saved yet.");
                return ToolResult.of(sb.toString().trim());
            }
        });

        reg.register(new ToolSpec("skill_inspect", "Inspect one saved skill: its version, steps, slots and guards.",
                ToolSpec.NET_NONE, "{\"skill_id\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String id = Y.str(args, "skill_id", Y.str(args, "id", "")).trim();
                String yaml = id.isEmpty() ? null : agent.repo.currentYaml(id);
                if (yaml == null) return ToolResult.failed("No skill called \"" + id + "\".");
                SkillDoc d = agent.repo.current(id);
                StringBuilder sb = new StringBuilder();
                sb.append(id).append(" - ").append(d.title()).append(" (v").append(d.version()).append(", ").append(d.origin()).append(")\n");
                sb.append("app: ").append(d.targetPkg()).append(" (").append(d.appLabel()).append(")\n");
                sb.append("steps: ").append(d.steps().size()).append(", guards: ").append(d.guardCount())
                        .append(", slots: ").append(d.slots().keySet()).append('\n');
                for (Map<String, Object> g : d.guards()) {
                    sb.append("guard ").append(Y.str(g, "id", "?")).append(" on ").append(Y.str(g, "attached_to", "?"))
                            .append(": ").append(Y.str(g, "why", "")).append('\n');
                }
                return ToolResult.of(sb.toString().trim());
            }
        });

        reg.register(new ToolSpec("run_skill", "Run a saved skill on the phone using the fast path (no model).",
                ToolSpec.NET_NONE, "{\"skill_id\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String id = Y.str(args, "skill_id", Y.str(args, "id", Y.str(args, "name", ""))).trim();
                if (id.isEmpty() || agent.repo.currentYaml(id) == null) return ToolResult.failed("No skill called \"" + id + "\".");
                ToolResult r = ToolResult.of("Starting skill " + id + " on the fast path.");
                r.finish = true;
                r.say = "Running \"" + agent.repo.current(id).title() + "\" on the fast path now.";
                return r;
            }
        });

        reg.register(new ToolSpec("automate_phone", "Automate another app on the phone to do a multi-step job (opens apps, taps, types, scrolls).",
                ToolSpec.NET_NONE, "{\"goal\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                String goal = Y.str(args, "goal", Y.str(args, "task", Y.str(args, "request", ""))).trim();
                if (goal.isEmpty()) return ToolResult.failed("automate_phone needs a goal.");
                ToolResult r = ToolResult.of("Handing the phone task to the automation runner: " + goal);
                r.finish = true;
                r.say = "I'll handle that on the phone now: " + goal;
                return r;
            }
        });
        return reg;
    }

    static String safeName(String requested, String lang) {
        String name = requested == null ? "" : requested.trim().replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "snippet";
        if (!name.contains(".")) name = name + "." + ext(lang);
        if (name.length() > 60) name = name.substring(0, 60);
        return name;
    }

    static String ext(String lang) {
        String l = lang == null ? "" : lang.toLowerCase(Locale.US);
        if (l.startsWith("py")) return "py";
        if (l.startsWith("kotlin") || l.equals("kt")) return "kt";
        if (l.equals("java")) return "java";
        if (l.startsWith("java")) return "js";
        if (l.equals("ts") || l.startsWith("typescript")) return "ts";
        if (l.startsWith("html")) return "html";
        if (l.startsWith("sql")) return "sql";
        if (l.startsWith("bash") || l.startsWith("sh") || l.startsWith("shell")) return "sh";
        if (l.startsWith("json")) return "json";
        if (l.startsWith("xml")) return "xml";
        if (l.startsWith("css")) return "css";
        if (l.equals("c")) return "c";
        if (l.contains("c++") || l.equals("cpp")) return "cpp";
        if (l.startsWith("go")) return "go";
        if (l.startsWith("rust") || l.equals("rs")) return "rs";
        if (l.startsWith("markdown") || l.equals("md")) return "md";
        return "txt";
    }

    static String noNet(Exception e) {
        String m = e.getMessage();
        return "I could not reach the web (" + (m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m)
                + "). Check the phone's connection and try again; nothing else was changed.";
    }

    static String httpGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(12000);
        c.setReadTimeout(18000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5");
        int code = c.getResponseCode();
        if (code >= 400) throw new IllegalStateException("server answered HTTP " + code);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        int total = 0;
        while ((n = in.read(buf)) > 0 && total < 2000000) {
            out.write(buf, 0, n);
            total += n;
        }
        in.close();
        c.disconnect();
        return new String(out.toByteArray(), "UTF-8");
    }
}
