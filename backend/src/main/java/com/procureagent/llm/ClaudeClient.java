package com.procureagent.llm;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The one place that talks to the LLM, so token use and errors are tracked together.
 * Works with the Claude API or any server that speaks its Messages format (OpenRouter, Ollama).
 */
@Component
@EnableConfigurationProperties(ClaudeProperties.class)
public class ClaudeClient {
    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);

    private final ClaudeProperties props;
    private final AnthropicClient client;

    public ClaudeClient(ClaudeProperties props) {
        this.props = props;
        this.client = props.enabled() ? build(props) : null;
        if (!props.enabled()) {
            log.info("No ANTHROPIC_API_KEY or LLM_BASE_URL set: running in scripted mode");
        } else {
            log.info("LLM enabled at {} (agent model {}, fast model {})",
                    props.hasBaseUrl() ? props.baseUrl() : "api.anthropic.com", props.agentModel(), props.fastModel());
        }
    }

    private static AnthropicClient build(ClaudeProperties props) {
        AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder();
        if (props.hasAuthToken()) {
            b.authToken(props.authToken()); // Authorization: Bearer, as OpenRouter expects
        } else {
            b.apiKey(props.hasKey() ? props.apiKey() : ClaudeProperties.PLACEHOLDER_KEY);
        }
        if (props.hasBaseUrl()) b.baseUrl(props.baseUrl());
        // Fail fast instead of the SDK default (10 minutes): a hung free model must not freeze a run.
        b.timeout(java.time.Duration.ofSeconds(60));
        b.maxRetries(2);
        return b.build();
    }

    public boolean enabled() {
        return client != null;
    }

    public ClaudeProperties props() {
        return props;
    }

    /** Sends a prepared request. Used by the agent loop for tool use. */
    public Message create(MessageCreateParams params) {
        if (client == null) throw new IllegalStateException("Claude is not configured");
        long t0 = System.currentTimeMillis();
        log.info("LLM call: model {}", params.model().asString());
        try {
            Message m = client.messages().create(params);
            log.info("LLM reply in {} ms from {}: stop {}, {} in / {} out tokens", System.currentTimeMillis() - t0,
                    m.model().asString(), m.stopReason().map(Object::toString).orElse("?"),
                    m.usage().inputTokens(), m.usage().outputTokens());
            return m;
        } catch (RuntimeException e) {
            log.warn("LLM call failed after {} ms: {}", System.currentTimeMillis() - t0, e.toString());
            throw e;
        }
    }

    /** Short single-turn text completion with the fast model. Empty when Claude is off or fails. */
    public Optional<String> quickText(String system, String prompt, long maxTokens) {
        if (client == null) return Optional.empty();
        try {
            Message m = create(MessageCreateParams.builder()
                    .model(props.fastModel())
                    .maxTokens(maxTokens)
                    .system(system)
                    .addUserMessage(prompt)
                    .build());
            String text = m.content().stream()
                    .map(ContentBlock::text)
                    .flatMap(Optional::stream)
                    .map(t -> t.text())
                    .collect(Collectors.joining("\n"))
                    .trim();
            return text.isEmpty() ? Optional.empty() : Optional.of(text);
        } catch (RuntimeException e) {
            log.warn("Claude quickText failed, using fallback: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
