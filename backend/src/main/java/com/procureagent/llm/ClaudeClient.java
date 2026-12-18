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

/** The one place that talks to the Claude API, so token use and errors are tracked together. */
@Component
@EnableConfigurationProperties(ClaudeProperties.class)
public class ClaudeClient {
    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);

    private final ClaudeProperties props;
    private final AnthropicClient client;

    public ClaudeClient(ClaudeProperties props) {
        this.props = props;
        this.client = props.enabled() ? AnthropicOkHttpClient.builder().apiKey(props.apiKey()).build() : null;
        log.info(props.enabled() ? "Claude enabled (agent model {})" : "No ANTHROPIC_API_KEY set: running in scripted mode",
                props.agentModel());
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
        return client.messages().create(params);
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
