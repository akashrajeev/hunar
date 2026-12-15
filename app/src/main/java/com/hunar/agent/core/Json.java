package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal dependency-free JSON reader/writer. Used by the JVM harness and on device. */
public final class Json {
    private Json() {}

    public static Object parse(String s) {
        if (s == null) throw new IllegalArgumentException("null json");
        Reader r = new Reader(s);
        r.ws();
        Object v = r.value();
        r.ws();
        if (r.i < s.length()) throw new IllegalArgumentException("trailing json at " + r.i);
        return v;
    }

    /** Parses and returns the first complete JSON object found inside text (models add prose around JSON). */
    public static Map<String, Object> parseObjectLoose(String text) {
        if (text == null) return null;
        int start = text.indexOf('{');
        while (start >= 0) {
            int depth = 0;
            boolean inStr = false, esc = false;
            for (int i = start; i < text.length(); i++) {
                char c = text.charAt(i);
                if (inStr) {
                    if (esc) esc = false;
                    else if (c == '\\') esc = true;
                    else if (c == '"') inStr = false;
                    continue;
                }
                if (c == '"') inStr = true;
                else if (c == '{') depth++;
                else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        try {
                            Object o = parse(text.substring(start, i + 1));
                            if (o instanceof Map) return asMap(o);
                        } catch (RuntimeException ignored) {
                            // keep scanning for a later object
                        }
                        start = text.indexOf('{', start + 1);
                        break;
                    }
                }
            }
            if (depth != 0) break;
            if (start < 0) break;
        }
        return null;
    }

    public static String write(Object o) {
        StringBuilder sb = new StringBuilder();
        write(o, sb);
        return sb.toString();
    }

    private static void write(Object o, StringBuilder sb) {
        if (o == null) { sb.append("null"); return; }
        if (o instanceof String) { quote((String) o, sb); return; }
        if (o instanceof Boolean) { sb.append(o.toString()); return; }
        if (o instanceof Number) {
            if (o instanceof Double || o instanceof Float) {
                double d = ((Number) o).doubleValue();
                if (d == Math.rint(d) && !Double.isInfinite(d) && Math.abs(d) < 1e15) sb.append((long) d);
                else sb.append(d);
            } else sb.append(o.toString());
            return;
        }
        if (o instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Object e0 : ((Map<?, ?>) o).entrySet()) {
                Map.Entry<?, ?> e = (Map.Entry<?, ?>) e0;
                if (!first) sb.append(',');
                first = false;
                quote(String.valueOf(e.getKey()), sb);
                sb.append(':');
                write(e.getValue(), sb);
            }
            sb.append('}');
            return;
        }
        if (o instanceof Iterable) {
            sb.append('[');
            boolean first = true;
            for (Object v : (Iterable<?>) o) {
                if (!first) sb.append(',');
                first = false;
                write(v, sb);
            }
            sb.append(']');
            return;
        }
        quote(String.valueOf(o), sb);
    }

    private static void quote(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asMap(Object o) {
        if (o instanceof Map) return (Map<String, Object>) o;
        return new LinkedHashMap<String, Object>();
    }

    public static String str(Map<String, Object> m, String k) { return str(m, k, null); }

    public static String str(Map<String, Object> m, String k, String def) {
        if (m == null) return def;
        Object o = m.get(k);
        if (o == null) return def;
        return String.valueOf(o);
    }

    public static int i(Map<String, Object> m, String k, int def) {
        if (m == null) return def;
        Object o = m.get(k);
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) {
            try { return Integer.parseInt(((String) o).trim()); } catch (RuntimeException ignored) { return def; }
        }
        return def;
    }

    public static long l(Map<String, Object> m, String k, long def) {
        if (m == null) return def;
        Object o = m.get(k);
        if (o instanceof Number) return ((Number) o).longValue();
        if (o instanceof String) {
            try { return Long.parseLong(((String) o).trim()); } catch (RuntimeException ignored) { return def; }
        }
        return def;
    }

    public static boolean b(Map<String, Object> m, String k, boolean def) {
        if (m == null) return def;
        Object o = m.get(k);
        if (o instanceof Boolean) return ((Boolean) o).booleanValue();
        if (o instanceof String) return Boolean.parseBoolean((String) o);
        return def;
    }

    public static Map<String, Object> map(Map<String, Object> m, String k) {
        if (m == null) return new LinkedHashMap<String, Object>();
        return asMap(m.get(k));
    }

    public static List<Object> list(Map<String, Object> m, String k) {
        List<Object> out = new ArrayList<Object>();
        if (m == null) return out;
        Object o = m.get(k);
        if (o instanceof List) {
            for (Object v : (List<?>) o) out.add(v);
        } else if (o != null) {
            out.add(o);
        }
        return out;
    }

    public static List<Map<String, Object>> maps(Map<String, Object> m, String k) {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Object o : list(m, k)) out.add(asMap(o));
        return out;
    }

    private static final class Reader {
        final String s;
        int i;

        Reader(String s) { this.s = s; }

        void ws() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++;
                else break;
            }
        }

        Object value() {
            ws();
            if (i >= s.length()) throw new IllegalArgumentException("unexpected end of json");
            char c = s.charAt(i);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't' || c == 'f') return bool();
            if (c == 'n') { expect("null"); return null; }
            return number();
        }

        void expect(String lit) {
            if (!s.startsWith(lit, i)) throw new IllegalArgumentException("bad literal at " + i);
            i += lit.length();
        }

        Boolean bool() {
            if (s.charAt(i) == 't') { expect("true"); return Boolean.TRUE; }
            expect("false");
            return Boolean.FALSE;
        }

        Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            i++;
            ws();
            if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
            while (true) {
                ws();
                String k = string();
                ws();
                if (s.charAt(i) != ':') throw new IllegalArgumentException("expected : at " + i);
                i++;
                m.put(k, value());
                ws();
                char c = s.charAt(i);
                if (c == ',') { i++; continue; }
                if (c == '}') { i++; return m; }
                throw new IllegalArgumentException("expected , or } at " + i);
            }
        }

        List<Object> array() {
            List<Object> out = new ArrayList<Object>();
            i++;
            ws();
            if (i < s.length() && s.charAt(i) == ']') { i++; return out; }
            while (true) {
                out.add(value());
                ws();
                char c = s.charAt(i);
                if (c == ',') { i++; continue; }
                if (c == ']') { i++; return out; }
                throw new IllegalArgumentException("expected , or ] at " + i);
            }
        }

        String string() {
            if (s.charAt(i) != '"') throw new IllegalArgumentException("expected string at " + i);
            i++;
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                        break;
                    default: sb.append(e);
                }
            }
        }

        Number number() {
            int start = i;
            while (i < s.length()) {
                char c = s.charAt(i);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') i++;
                else break;
            }
            String t = s.substring(start, i);
            if (t.indexOf('.') < 0 && t.indexOf('e') < 0 && t.indexOf('E') < 0) {
                try { return Long.valueOf(Long.parseLong(t)); } catch (RuntimeException ignored) { }
            }
            return Double.valueOf(Double.parseDouble(t));
        }
    }
}
