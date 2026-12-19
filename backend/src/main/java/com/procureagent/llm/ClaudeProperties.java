package com.procureagent.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * LLM settings. By default the agent calls the Claude API with ANTHROPIC_API_KEY.
 * Set baseUrl to use any server that speaks the Claude Messages API:
 * OpenRouter (https://openrouter.ai/api, key sent as a bearer token in authToken) or a
 * local Ollama (http://localhost:11434, no real key needed). With nothing set, the app
 * runs in scripted mode. Keys come from the environment and are never committed.
 */
@ConfigurationProperties(prefix = "procure.claude")
public record ClaudeProperties(String apiKey, String authToken, String baseUrl, String agentModel, String fastModel,
                               int maxSteps, int maxSeconds) {
    /** Placeholder key for servers that ignore it, like a local Ollama. */
    static final String PLACEHOLDER_KEY = "ollama";

    public ClaudeProperties {
        if (agentModel == null || agentModel.isBlank()) agentModel = "claude-sonnet-5-5";
        if (fastModel == null || fastModel.isBlank()) fastModel = "claude-haiku-5-5";
        if (maxSteps <= 0) maxSteps = 25;
        if (maxSeconds <= 0) maxSeconds = 180;
    }

    public boolean hasKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    public boolean hasAuthToken() {
        return authToken != null && !authToken.isBlank();
    }

    public boolean hasBaseUrl() {
        return baseUrl != null && !baseUrl.isBlank();
    }

    public boolean enabled() {
        return hasKey() || hasAuthToken() || hasBaseUrl();
    }
}
