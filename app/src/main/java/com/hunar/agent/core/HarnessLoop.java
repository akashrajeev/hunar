package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The all-in-one harness loop: one JSON tool call per model turn, bounded to six turns, with
 * rolling conversation history and frozen memory. Pure logic over an InferenceEngine and a
 * ToolRegistry, so the JVM harness can drive it with a scripted model and the phone drives it with
 * Qwen 3.5 4B. The model is the compiler: one bad reply becomes a plain answer, never a crash.
 */
public final class HarnessLoop {
    public static final int MAX_TOOL_TURNS = 6;
    public static final int MAX_HISTORY_MESSAGES = 6;

    public interface Listener {
        void onToolEvent(TraceEvent event);
    }

    public interface Cancel {
        boolean cancelled();
    }

    public static final class Result {
        public String answer = "";
        public int toolTurns;
        public int promptChars;
        public boolean cancelled;
        public String pendingSkillId = "";
        public String pendingGoal = "";
        public String code = "";
        public String language = "";
        public String filename = "";
        public long latencyMs;
        public final List<TraceEvent> events = new ArrayList<TraceEvent>();
    }

    private HarnessLoop() {}

    public static Result run(InferenceEngine engine, ToolRegistry registry, String userText,
                             List<Map<String, Object>> conversation, String userMemory, String deviceMemory,
                             int maxTurns, Listener listener, Cancel cancel) {
        Result out = new Result();
        long started = System.currentTimeMillis();
        if (engine == null) {
            out.answer = "I need the local model for that, and none is loaded.";
            return out;
        }
        if (registry == null) registry = new ToolRegistry();
        List<String> observations = new ArrayList<String>();
        int turns = Math.max(1, Math.min(maxTurns, MAX_TOOL_TURNS));
        for (int i = 0; i < turns; i++) {
            if (cancel != null && cancel.cancelled()) {
                out.cancelled = true;
                out.answer = "Stopped. The model is unloaded.";
                break;
            }
            String prompt = buildPrompt(userText, registry, userMemory, deviceMemory, conversation, observations);
            out.promptChars = prompt.length();
            String reply;
            try {
                reply = engine.complete(prompt, 1024);
            } catch (Exception e) {
                out.answer = "The model could not answer: " + plain(e.getMessage());
                break;
            }
            String text = reply == null ? "" : reply.trim();
            Map<String, Object> m = Json.parseObjectLoose(text);
            if (m == null) {
                // Not JSON: Qwen answered in prose. That is a fine final answer, not an error.
                out.answer = text.isEmpty() ? "I did not get an answer." : stripFence(text);
                break;
            }
            String tool = Y.str(m, "tool", Y.str(m, "name", Y.str(m, "action", ""))).trim();
            Map<String, Object> args = Y.map(m, "args");
            if (args.isEmpty()) args = m;
            if (tool.isEmpty() || "answer_user".equals(tool) || "final_answer".equals(tool) || "answer".equals(tool)) {
                String answer = Y.str(args, "answer", Y.str(args, "text", Y.str(args, "response", Y.str(m, "answer", Y.str(m, "text", text)))));
                out.answer = stripFence(answer).trim();
                if (out.answer.isEmpty()) out.answer = text;
                break;
            }
            ToolSpec spec = registry.spec(tool);
            long t0 = System.currentTimeMillis();
            ToolResult r = registry.call(tool, args);
            long took = System.currentTimeMillis() - t0;
            TraceEvent ev = new TraceEvent(TraceEvent.TOOL, String.valueOf(i + 1), tool, argsPreview(args),
                    r.ok ? "ok" : "failed", r.ok, took);
            ev.net = spec == null ? ToolSpec.NET_NONE : spec.net;
            ev.detail = r.preview;
            ev.code = r.code == null ? "" : r.code;
            ev.language = r.language == null ? "" : r.language;
            ev.filename = r.filename == null ? "" : r.filename;
            out.events.add(ev);
            if (listener != null) listener.onToolEvent(ev);
            out.toolTurns++;
            if (r.finish) {
                out.answer = r.say != null && !r.say.trim().isEmpty() ? r.say.trim() : r.output.trim();
                if ("run_skill".equals(tool)) out.pendingSkillId = str(args, "skill_id", str(args, "id", str(args, "name", "")));
                if ("automate_phone".equals(tool)) out.pendingGoal = str(args, "goal", str(args, "task", str(args, "request", "")));
                break;
            }
            if (!r.code.isEmpty()) {
                out.code = r.code;
                out.language = r.language;
                out.filename = r.filename;
                out.answer = r.say != null && !r.say.trim().isEmpty() ? r.say.trim()
                        : "Here is the " + (r.language.isEmpty() ? "code" : r.language) + " code"
                        + (r.filename.isEmpty() ? "." : ", saved as " + r.filename + ".");
                break;
            }
            observations.add("Observation from " + tool + ":\n" + truncate(r.output, 2200));
        }
        if (out.answer.isEmpty() && !out.cancelled) {
            out.answer = observations.isEmpty() ? "I stopped without an answer."
                    : "I used all " + turns + " tool turns. Last observation: " + truncate(observations.get(observations.size() - 1), 400);
        }
        out.latencyMs = System.currentTimeMillis() - started;
        return out;
    }

    public static String buildPrompt(String userText, ToolRegistry registry, String userMemory, String deviceMemory,
                                     List<Map<String, Object>> conversation, List<String> observations) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are Hunar, a personal AI assistant running locally on an Android phone with Qwen 3.5 4B. ");
        sb.append("You can chat, write code, search and read the live web, remember facts, inspect saved skills, and automate the phone.\n");
        sb.append("Reply with exactly one JSON object and nothing else, calling one tool per turn.\n");
        sb.append("Tools:\n").append(registry == null ? "" : registry.describeForPrompt());
        sb.append("Format: {\"tool\":\"<name>\",\"args\":{...}}\n");
        sb.append("Rules:\n");
        sb.append("- Greetings, questions, explanations, summaries: {\"tool\":\"answer_user\",\"args\":{\"answer\":\"...\"}}.\n");
        sb.append("- Coding requests: call write_code with language, filename and the complete code in code. Do not use markdown fences.\n");
        sb.append("- Live or current facts (news, prices, weather, scores, today): call web_search, optionally web_fetch a result, then answer_user.\n");
        sb.append("- Asking to operate another app on the phone (open, set, book, play, message, fill a form, search in an app): call automate_phone with the user's goal.\n");
        sb.append("- run_skill runs a saved skill by id; skill_list lists them.\n");
        sb.append("- Max ").append(MAX_TOOL_TURNS).append(" tool turns. Be concise.\n");
        if (userMemory != null && !userMemory.trim().isEmpty()) {
            sb.append("User memory: ").append(truncate(userMemory.trim(), 1200)).append('\n');
        }
        if (deviceMemory != null && !deviceMemory.trim().isEmpty()) {
            sb.append("Device facts: ").append(truncate(deviceMemory.trim(), 400)).append('\n');
        }
        if (conversation != null && !conversation.isEmpty()) {
            sb.append("Earlier conversation:\n");
            for (Map<String, Object> msg : conversation) {
                String role = Y.str(msg, "role", "user");
                String content = Y.str(msg, "content", "");
                sb.append(role).append(": ").append(truncate(content, 400)).append('\n');
            }
        }
        sb.append("User: ").append(userText).append('\n');
        for (String o : observations) sb.append(o).append('\n');
        sb.append("Your JSON reply:");
        return sb.toString();
    }

    static String argsPreview(Map<String, Object> args) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> e : args.entrySet()) {
            if ("tool".equals(e.getKey()) || "action".equals(e.getKey())) continue;
            if (sb.length() > 0) sb.append(", ");
            String v = String.valueOf(e.getValue()).replace('\n', ' ').replace('\r', ' ').trim();
            if (v.length() > 70) v = v.substring(0, 67) + "...";
            sb.append(e.getKey()).append("=").append(v);
        }
        return sb.toString();
    }

    static String str(Map<String, Object> m, String k, String def) {
        String v = Y.str(m, k, def);
        return v == null ? "" : v.trim();
    }

    static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "\n...(shortened)";
    }

    static String plain(String s) {
        return s == null || s.trim().isEmpty() ? "unknown error" : s.trim();
    }

    public static String stripFence(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.startsWith("```")) {
            int firstNl = t.indexOf('\n');
            if (firstNl > 0) t = t.substring(firstNl + 1);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    /** Rolling conversation: keeps the most recent exchanges so the prompt stays bounded. */
    public static void appendExchange(List<Map<String, Object>> conversation, String user, String assistant) {
        if (conversation == null) return;
        Map<String, Object> u = new LinkedHashMap<String, Object>();
        u.put("role", "user");
        u.put("content", user == null ? "" : user);
        conversation.add(u);
        Map<String, Object> a = new LinkedHashMap<String, Object>();
        a.put("role", "assistant");
        a.put("content", assistant == null ? "" : assistant);
        conversation.add(a);
        while (conversation.size() > MAX_HISTORY_MESSAGES) conversation.remove(0);
    }
}
