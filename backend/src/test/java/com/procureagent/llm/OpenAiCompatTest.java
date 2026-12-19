package com.procureagent.llm;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenAiCompatTest {

    private static MessageCreateParams.Builder agentRequest() {
        Tool.InputSchema.Properties props = Tool.InputSchema.Properties.builder()
                .putAdditionalProperty("item", JsonValue.from(Map.of("type", "string")))
                .build();
        return MessageCreateParams.builder()
                .model("openai/gpt-oss-120b")
                .maxTokens(4096)
                .system("You are a procurement agent.")
                .addUserMessage("Need 5 laptops")
                .addTool(Tool.builder().name("get_quotes").description("Get supplier quotes")
                        .inputSchema(Tool.InputSchema.builder().properties(props).required(List.of("item")).build())
                        .build());
    }

    private static JsonNode groqReply(String json) throws Exception {
        return OpenAiCompat.MAPPER.readTree(json);
    }

    @Test
    void requestCarriesSystemUserAndTools() {
        JsonNode req = OpenAiCompat.toOpenAi(agentRequest().build());
        assertEquals("openai/gpt-oss-120b", req.path("model").asText());
        assertEquals(4096, req.path("max_tokens").asInt());
        assertEquals("low", req.path("reasoning_effort").asText());
        assertEquals("system", req.at("/messages/0/role").asText());
        assertEquals("You are a procurement agent.", req.at("/messages/0/content").asText());
        assertEquals("user", req.at("/messages/1/role").asText());
        assertEquals("Need 5 laptops", req.at("/messages/1/content").asText());
        assertEquals("function", req.at("/tools/0/type").asText());
        assertEquals("get_quotes", req.at("/tools/0/function/name").asText());
        assertEquals("object", req.at("/tools/0/function/parameters/type").asText());
        assertEquals("item", req.at("/tools/0/function/parameters/required/0").asText());
    }

    @Test
    void toolCallRoundTrip() throws Exception {
        Message reply = OpenAiCompat.fromOpenAi(groqReply("""
                {"id":"chatcmpl-1","model":"openai/gpt-oss-120b",
                 "choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","content":"Checking quotes.",
                   "tool_calls":[{"id":"call_1","type":"function",
                     "function":{"name":"get_quotes","arguments":"{\\"item\\":\\"laptop\\",\\"qty\\":5}"}}]}}],
                 "usage":{"prompt_tokens":1200,"completion_tokens":40}}"""));

        assertEquals(1200, reply.usage().inputTokens());
        assertEquals(40, reply.usage().outputTokens());
        assertEquals("openai/gpt-oss-120b", reply.model().asString());
        List<ToolUseBlock> uses = reply.content().stream().map(ContentBlock::toolUse)
                .flatMap(java.util.Optional::stream).toList();
        assertEquals(1, uses.size());
        assertEquals("call_1", uses.get(0).id());
        @SuppressWarnings("unchecked")
        Map<String, Object> input = uses.get(0)._input().convert(Map.class);
        assertEquals("laptop", input.get("item"));
        assertEquals(5, ((Number) input.get("qty")).intValue());

        // The agent loop adds the reply and then the tool results, exactly as it does for Claude.
        MessageCreateParams.Builder params = agentRequest();
        params.addMessage(reply);
        params.addUserMessageOfContentBlockParams(List.of(ContentBlockParam.ofToolResult(
                ToolResultBlockParam.builder().toolUseId("call_1").content("{\"quotes\":3}").isError(false).build())));

        JsonNode req = OpenAiCompat.toOpenAi(params.build());
        JsonNode assistant = req.at("/messages/2");
        assertEquals("assistant", assistant.path("role").asText());
        assertEquals("Checking quotes.", assistant.path("content").asText());
        assertEquals("call_1", assistant.at("/tool_calls/0/id").asText());
        assertEquals("get_quotes", assistant.at("/tool_calls/0/function/name").asText());
        JsonNode args = OpenAiCompat.MAPPER.readTree(assistant.at("/tool_calls/0/function/arguments").asText());
        assertEquals("laptop", args.path("item").asText());

        JsonNode tool = req.at("/messages/3");
        assertEquals("tool", tool.path("role").asText());
        assertEquals("call_1", tool.path("tool_call_id").asText());
        assertEquals("{\"quotes\":3}", tool.path("content").asText());
        assertEquals(4, req.path("messages").size());
    }

    @Test
    void plainTextReplyAndBadArguments() throws Exception {
        Message text = OpenAiCompat.fromOpenAi(groqReply("""
                {"id":"x","model":"m","choices":[{"finish_reason":"stop","message":{"content":"All done."}}],
                 "usage":{"prompt_tokens":10,"completion_tokens":3}}"""));
        assertEquals("All done.", text.content().get(0).text().orElseThrow().text());
        assertFalse(text.content().stream().anyMatch(b -> b.toolUse().isPresent()));

        Message bad = OpenAiCompat.fromOpenAi(groqReply("""
                {"id":"y","model":"m","choices":[{"finish_reason":"tool_calls","message":{"content":null,
                  "tool_calls":[{"id":"c","function":{"name":"pay","arguments":"not json"}}]}}]}"""));
        ToolUseBlock use = bad.content().get(0).toolUse().orElseThrow();
        assertEquals("pay", use.name());
        assertTrue(use._input().convert(Map.class).isEmpty());
    }

    @Test
    void groqUrlsSwitchToOpenAiFormat() {
        assertTrue(props("https://api.groq.com/openai/v1", null).openAiFormat());
        assertFalse(props("https://openrouter.ai/api", null).openAiFormat());
        assertFalse(props("http://localhost:11434", null).openAiFormat());
        assertTrue(props("http://localhost:11434/v1", "openai").openAiFormat());
        assertFalse(props("https://api.groq.com/openai/v1", "anthropic").openAiFormat());
    }

    private static ClaudeProperties props(String baseUrl, String format) {
        return new ClaudeProperties(null, "k", baseUrl, format, null, null, 0, 0);
    }
}
