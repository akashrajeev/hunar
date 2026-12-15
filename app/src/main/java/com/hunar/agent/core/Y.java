package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small helpers for building and reading nested maps/lists. */
public final class Y {
    private Y() {}

    public static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    public static List<Object> list(Object... items) {
        List<Object> l = new ArrayList<Object>();
        for (Object o : items) l.add(o);
        return l;
    }

    public static String str(Map<String, Object> m, String k) { return Json.str(m, k); }

    public static String str(Map<String, Object> m, String k, String def) { return Json.str(m, k, def); }

    public static int i(Map<String, Object> m, String k, int def) { return Json.i(m, k, def); }

    public static boolean b(Map<String, Object> m, String k, boolean def) { return Json.b(m, k, def); }

    public static Map<String, Object> map(Map<String, Object> m, String k) { return Json.map(m, k); }

    public static List<Map<String, Object>> maps(Map<String, Object> m, String k) { return Json.maps(m, k); }

    public static List<Object> list(Map<String, Object> m, String k) { return Json.list(m, k); }

    /** true when the value is present and not an empty string. */
    public static boolean has(Map<String, Object> m, String k) {
        Object o = m == null ? null : m.get(k);
        return o != null && !(o instanceof String && ((String) o).trim().isEmpty());
    }
}
