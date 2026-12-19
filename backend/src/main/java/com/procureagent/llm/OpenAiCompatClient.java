package com.procureagent.llm;

import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Calls an OpenAI-compatible chat-completions server (Groq, or Ollama's /v1) with requests the agent
 * built in the Claude format. Waits and retries when the free tier's per-minute limit is hit.
 */
final class OpenAiCompatClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatClient.class);
    private static final int MAX_ATTEMPTS = 4;
    private static final long MAX_WAIT_SECONDS = 30;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final URI endpoint;
    private final String token;

    OpenAiCompatClient(String baseUrl, String token) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.endpoint = URI.create(base + "/chat/completions");
        this.token = token;
    }

    Message create(MessageCreateParams params) {
        String body = OpenAiCompat.toOpenAi(params).toString();
        for (int attempt = 1; ; attempt++) {
            HttpRequest.Builder req = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(60)) // same as the Claude client: a hung free model must not freeze a run
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (token != null && !token.isBlank()) req.header("Authorization", "Bearer " + token);

            HttpResponse<String> res;
            try {
                res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                if (attempt < MAX_ATTEMPTS) {
                    sleep(2L * attempt);
                    continue;
                }
                throw new LlmException("Could not reach the LLM at " + endpoint.getHost() + ": " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LlmException("Interrupted while calling the LLM", e);
            }

            int status = res.statusCode();
            if (status / 100 == 2) {
                try {
                    return OpenAiCompat.fromOpenAi(OpenAiCompat.MAPPER.readTree(res.body()));
                } catch (IOException e) {
                    throw new LlmException("The LLM sent a reply that is not JSON", e);
                }
            }
            boolean retryable = status == 429 || status >= 500 || isToolUseFailed(status, res.body());
            if (retryable && attempt < MAX_ATTEMPTS) {
                long wait = status == 429 ? retryAfter(res) : 2L * attempt;
                if (wait <= MAX_WAIT_SECONDS) {
                    log.info("LLM returned {}; retrying in {}s (attempt {}/{})", status, wait, attempt + 1, MAX_ATTEMPTS);
                    sleep(wait);
                    continue;
                }
            }
            throw new LlmException("LLM error " + status + " from " + endpoint.getHost() + ": " + snippet(res.body()), null);
        }
    }

    /**
     * Groq answers 400 tool_use_failed or output_parse_failed when the model wrote a malformed tool call or
     * plain text it could not parse; another try usually works.
     */
    private static boolean isToolUseFailed(int status, String body) {
        return status == 400 && body != null
                && (body.contains("tool_use_failed") || body.contains("output_parse_failed"));
    }

    /** Seconds to wait from the retry-after header (Groq sends it on 429), defaulting to 10. */
    private static long retryAfter(HttpResponse<String> res) {
        return res.headers().firstValue("retry-after").map(v -> {
            try {
                return (long) Math.ceil(Double.parseDouble(v.trim()));
            } catch (NumberFormatException e) {
                return 10L;
            }
        }).orElse(10L);
    }

    private static String snippet(String body) {
        if (body == null) return "";
        String s = body.replaceAll("\\s+", " ");
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }

    private static void sleep(long seconds) {
        try {
            Thread.sleep(Duration.ofSeconds(Math.max(1, seconds)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Interrupted while waiting to retry the LLM", e);
        }
    }

    static final class LlmException extends RuntimeException {
        LlmException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
