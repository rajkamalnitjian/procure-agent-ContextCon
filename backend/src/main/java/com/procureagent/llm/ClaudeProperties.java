package com.procureagent.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Claude settings. The API key comes from the ANTHROPIC_API_KEY environment variable
 * and is never committed. With no key the app runs in scripted mode.
 */
@ConfigurationProperties(prefix = "procure.claude")
public record ClaudeProperties(String apiKey, String agentModel, String fastModel, int maxSteps, int maxSeconds) {
    public ClaudeProperties {
        if (agentModel == null || agentModel.isBlank()) agentModel = "claude-sonnet-5-5";
        if (fastModel == null || fastModel.isBlank()) fastModel = "claude-haiku-5-5";
        if (maxSteps <= 0) maxSteps = 25;
        if (maxSeconds <= 0) maxSeconds = 180;
    }

    public boolean enabled() {
        return apiKey != null && !apiKey.isBlank();
    }
}
