package com.procureagent.agent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Result of a tool call. pause=true stops the run until a person acts
 * (a requester answers, a manager approves, or a human takes over).
 */
public record ToolResult(Map<String, Object> data, String reason, boolean error, boolean pause, boolean finish) {

    public static ToolResult ok(String reason, Map<String, Object> data) {
        return new ToolResult(data, reason, false, false, false);
    }

    public static ToolResult pause(String reason, Map<String, Object> data) {
        return new ToolResult(data, reason, false, true, false);
    }

    public static ToolResult finish(String reason, Map<String, Object> data) {
        return new ToolResult(data, reason, false, false, true);
    }

    public static ToolResult error(String reason) {
        return new ToolResult(Map.of(), reason, true, false, false);
    }

    /** What the model sees: the data plus the reason. */
    public Map<String, Object> forModel() {
        Map<String, Object> out = new LinkedHashMap<>(data);
        out.put("reason", reason);
        if (error) out.put("error", true);
        return out;
    }
}
