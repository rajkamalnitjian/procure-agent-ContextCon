package com.procureagent.llm;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Translates between the Claude Messages format the agent loop uses and the OpenAI chat-completions
 * format that Groq (and other OpenAI-compatible servers) speak. Pure functions, so the agent loop and
 * tools stay unchanged whichever provider is behind them.
 */
final class OpenAiCompat {
    static final JsonMapper MAPPER = ObjectMappers.jsonMapper();

    private OpenAiCompat() {
    }

    /** Claude request → OpenAI chat-completions request body. */
    static ObjectNode toOpenAi(MessageCreateParams params) {
        JsonNode body = MAPPER.valueToTree(params._body());
        ObjectNode out = MAPPER.createObjectNode();
        out.put("model", body.path("model").asText());
        if (body.has("max_tokens")) out.put("max_tokens", body.path("max_tokens").asLong());
        // gpt-oss models reason before answering, and that counts against max_tokens and the
        // per-minute token limit. Low effort is plenty for tool choice and keeps short replies from coming back empty.
        if (out.path("model").asText().contains("gpt-oss")) out.put("reasoning_effort", "low");

        ArrayNode messages = out.putArray("messages");
        String system = text(body.path("system"));
        if (!system.isEmpty()) messages.addObject().put("role", "system").put("content", system);

        for (JsonNode m : body.path("messages")) {
            String role = m.path("role").asText();
            JsonNode content = m.path("content");
            if ("assistant".equals(role)) {
                messages.add(assistant(content));
            } else {
                user(content, messages);
            }
        }

        JsonNode tools = body.path("tools");
        if (tools.isArray() && !tools.isEmpty()) {
            ArrayNode list = out.putArray("tools");
            for (JsonNode t : tools) {
                ObjectNode fn = list.addObject().put("type", "function").putObject("function");
                fn.put("name", t.path("name").asText());
                if (t.has("description")) fn.put("description", t.path("description").asText());
                fn.set("parameters", t.has("input_schema") ? t.get("input_schema")
                        : MAPPER.createObjectNode().put("type", "object"));
            }
        }
        return out;
    }

    /** OpenAI chat-completions response → Claude Message. */
    static Message fromOpenAi(JsonNode response) {
        JsonNode choice = response.path("choices").path(0);
        JsonNode msg = choice.path("message");

        ObjectNode out = MAPPER.createObjectNode();
        out.put("id", response.path("id").asText("msg_openai"));
        out.put("type", "message");
        out.put("role", "assistant");
        out.put("model", response.path("model").asText(""));
        ArrayNode content = out.putArray("content");

        String text = msg.path("content").isTextual() ? msg.path("content").asText().trim() : "";
        if (!text.isEmpty()) content.addObject().put("type", "text").put("text", text);

        JsonNode calls = msg.path("tool_calls");
        for (JsonNode c : calls) {
            JsonNode fn = c.path("function");
            content.addObject()
                    .put("type", "tool_use")
                    .put("id", c.path("id").asText())
                    .put("name", fn.path("name").asText())
                    .set("input", arguments(fn.path("arguments")));
        }

        String finish = choice.path("finish_reason").asText("");
        String stop = calls.isArray() && !calls.isEmpty() ? "tool_use"
                : "length".equals(finish) ? "max_tokens" : "end_turn";
        out.put("stop_reason", stop);
        out.putNull("stop_sequence");
        out.putNull("container");

        JsonNode usage = response.path("usage");
        ObjectNode u = out.putObject("usage");
        u.put("input_tokens", usage.path("prompt_tokens").asLong(0));
        u.put("output_tokens", usage.path("completion_tokens").asLong(0));
        u.putNull("cache_creation_input_tokens");
        u.putNull("cache_read_input_tokens");
        u.putNull("server_tool_use");
        u.putNull("service_tier");
        try {
            return MAPPER.treeToValue(out, Message.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not read the LLM reply: " + e.getOriginalMessage(), e);
        }
    }

    private static ObjectNode assistant(JsonNode content) {
        ObjectNode a = MAPPER.createObjectNode().put("role", "assistant");
        if (content.isTextual()) {
            a.put("content", content.asText());
            return a;
        }
        List<String> texts = new ArrayList<>();
        ArrayNode calls = MAPPER.createArrayNode();
        for (JsonNode b : content) {
            switch (b.path("type").asText()) {
                case "text" -> texts.add(b.path("text").asText());
                case "tool_use" -> {
                    ObjectNode call = calls.addObject().put("id", b.path("id").asText()).put("type", "function");
                    call.putObject("function")
                            .put("name", b.path("name").asText())
                            .put("arguments", b.path("input").isMissingNode() ? "{}" : b.path("input").toString());
                }
                default -> { /* thinking and other blocks have no OpenAI equivalent */ }
            }
        }
        String joined = String.join("\n", texts).trim();
        if (joined.isEmpty()) a.putNull("content");
        else a.put("content", joined);
        if (!calls.isEmpty()) a.set("tool_calls", calls);
        return a;
    }

    /** A user turn: tool results become "tool" messages (which must directly follow the assistant turn). */
    private static void user(JsonNode content, ArrayNode messages) {
        if (content.isTextual()) {
            messages.addObject().put("role", "user").put("content", content.asText());
            return;
        }
        List<String> texts = new ArrayList<>();
        for (JsonNode b : content) {
            switch (b.path("type").asText()) {
                case "tool_result" -> {
                    String result = text(b.path("content"));
                    if (b.path("is_error").asBoolean(false)) result = "ERROR: " + result;
                    messages.addObject()
                            .put("role", "tool")
                            .put("tool_call_id", b.path("tool_use_id").asText())
                            .put("content", result);
                }
                case "text" -> texts.add(b.path("text").asText());
                default -> { }
            }
        }
        if (!texts.isEmpty()) messages.addObject().put("role", "user").put("content", String.join("\n", texts));
    }

    /** A string, or the joined text of an array of text blocks. */
    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return "";
        if (node.isTextual()) return node.asText();
        List<String> parts = new ArrayList<>();
        for (JsonNode b : node) {
            if (b.has("text")) parts.add(b.path("text").asText());
        }
        return String.join("\n", parts);
    }

    /** OpenAI sends tool arguments as a JSON string; an unreadable one becomes an empty input. */
    private static JsonNode arguments(JsonNode args) {
        if (args.isObject()) return args;
        String s = args.asText("").trim();
        if (s.isEmpty()) return MAPPER.createObjectNode();
        try {
            JsonNode parsed = MAPPER.readTree(s);
            return parsed.isObject() ? parsed : MAPPER.createObjectNode();
        } catch (JsonProcessingException e) {
            return MAPPER.createObjectNode();
        }
    }
}
