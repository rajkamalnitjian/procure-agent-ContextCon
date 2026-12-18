package com.procureagent.agent;

import java.util.Map;

/** Safe readers for tool input maps that came from the model. */
public final class Inputs {
    private Inputs() {}

    public static String str(Map<String, Object> in, String key) {
        Object v = in.get(key);
        return v == null ? null : String.valueOf(v);
    }

    public static Long lng(Map<String, Object> in, String key) {
        Object v = in.get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        return Long.parseLong(String.valueOf(v).replaceAll("[^0-9-]", ""));
    }

    public static int integer(Map<String, Object> in, String key, int def) {
        Long v = lng(in, key);
        return v == null ? def : v.intValue();
    }

    public static boolean bool(Map<String, Object> in, String key) {
        Object v = in.get(key);
        return v instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(v));
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> map(Map<String, Object> in, String key) {
        Object v = in.get(key);
        return v instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    public static Map<String, Object> prop(String type, String description) {
        return Map.of("type", type, "description", description);
    }
}
