package com.procureagent.agent;

import java.util.List;
import java.util.Map;

/**
 * A capability the agent can call. Each tool is a Spring bean with a JSON schema.
 * Every result must contain a "reason" so the decision log can show why.
 */
public interface AgentTool {
    String name();

    String description();

    /** JSON-schema "properties" object for the tool input. */
    Map<String, Object> properties();

    List<String> required();

    ToolResult execute(ToolContext ctx, Map<String, Object> input);
}
