package com.procureagent.agent;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.procureagent.approval.ApprovalService.ApprovalDecided;
import com.procureagent.audit.AuditService;
import com.procureagent.common.Json;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.IntakeService.RequesterReplied;
import com.procureagent.intake.RequestStatus;
import com.procureagent.llm.ClaudeClient;
import com.procureagent.negotiation.NegotiationSimulator.SupplierReplied;
import com.procureagent.order.OrderService;
import com.procureagent.order.PurchaseOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Runs the agent for a request: Claude's tool-use loop when an API key is set, otherwise
 * the scripted planner. Every tool call is stored as an agent step. A run stops when a tool
 * pauses (waiting for a person), finishes (escalated), or Claude ends its turn.
 */
@Service
public class AgentOrchestrator {
    private static final Logger log = LoggerFactory.getLogger(AgentOrchestrator.class);

    private final Map<String, AgentTool> tools;
    private final ClaudeClient claude;
    private final StateSummary state;
    private final ScriptedAgent scripted;
    private final AgentRunRepository runs;
    private final AgentStepRepository steps;
    private final IntakeService intake;
    private final OrderService orders;
    private final AuditService audit;

    public AgentOrchestrator(List<AgentTool> tools, ClaudeClient claude, StateSummary state, ScriptedAgent scripted,
                             AgentRunRepository runs, AgentStepRepository steps, IntakeService intake,
                             OrderService orders, AuditService audit) {
        this.tools = tools.stream().collect(Collectors.toMap(AgentTool::name, Function.identity()));
        this.claude = claude;
        this.state = state;
        this.scripted = scripted;
        this.runs = runs;
        this.steps = steps;
        this.intake = intake;
        this.orders = orders;
        this.audit = audit;
    }

    /** How a run ended. */
    public enum Outcome { WAITING, DONE, FAILED }

    @Async
    public void startAsync(Long requestId) {
        run(requestId);
    }

    @Async
    @TransactionalEventListener
    public void onRequesterReplied(RequesterReplied e) {
        // Only an answer to a clarifying question resumes the agent. A chat message on a request that is
        // finished, escalated or waiting for a manager must not restart the purchase.
        if (intake.get(e.requestId()).status != RequestStatus.CLARIFYING) {
            log.info("Ignoring reply on request {}: not waiting for an answer", e.requestId());
            return;
        }
        run(e.requestId());
    }

    @Async
    @TransactionalEventListener
    public void onEscalationResolved(com.procureagent.escalation.EscalationService.EscalationResolved e) {
        // Only "send back to the agent" resumes; cancel and close are end states.
        if ("RESUME".equals(e.action())) run(e.requestId());
    }

    @Async
    @TransactionalEventListener
    public void onSupplierReplied(SupplierReplied e) {
        run(e.requestId());
    }

    @Async
    @TransactionalEventListener
    public void onApprovalDecided(ApprovalDecided e) {
        if (e.approved()) {
            run(e.requestId());
        } else {
            intake.setStatus(e.requestId(), RequestStatus.CANCELLED);
            audit.record(e.requestId(), "SYSTEM", "REQUEST_CANCELLED", "Request cancelled after rejection",
                    e.comment(), null);
        }
    }

    public List<AgentRun> runsFor(Long requestId) {
        return runs.findByRequestIdOrderByIdDesc(requestId);
    }

    public List<AgentStep> stepsFor(Long runId) {
        return steps.findByRunIdOrderBySeqAsc(runId);
    }

    /** Runs synchronously. Public so tests and the scripted demo can drive it directly. */
    /** One lock per request, so a slow LLM call for one request never blocks the others. */
    private final java.util.concurrent.ConcurrentHashMap<Long, Object> locks =
            new java.util.concurrent.ConcurrentHashMap<>();

    public Outcome run(Long requestId) {
        synchronized (locks.computeIfAbsent(requestId, k -> new Object())) {
            return runLocked(requestId);
        }
    }

    private Outcome runLocked(Long requestId) {
        // A run left RUNNING by a crash or restart must not block the request forever.
        Instant stale = Instant.now().minusSeconds(claude.props().maxSeconds() + 120L);
        for (AgentRun old : runs.findByRequestIdAndStatus(requestId, "RUNNING")) {
            if (old.startedAt != null && old.startedAt.isBefore(stale)) {
                log.warn("Marking stale run {} for request {} as FAILED", old.id, requestId);
                old.status = "FAILED";
                old.endedAt = Instant.now();
                runs.save(old);
            }
        }
        if (runs.existsByRequestIdAndStatus(requestId, "RUNNING")) {
            log.info("Run already in progress for request {}", requestId);
            return Outcome.WAITING;
        }
        log.info("Starting agent run for request {}", requestId);
        String notRunnable = whyNotRunnable(intake.get(requestId).status, orders.forRequest(requestId));
        if (notRunnable != null) {
            log.info("Not starting the agent for request {}: {}", requestId, notRunnable);
            audit.record(requestId, "SYSTEM", "AGENT_NOT_STARTED", "Agent not started: " + notRunnable, null, null);
            return Outcome.DONE;
        }
        AgentRun run = new AgentRun();
        run.requestId = requestId;
        run.status = "RUNNING";
        run.model = claude.enabled() ? claude.props().agentModel() : "scripted";
        run.startedAt = Instant.now();
        run = runs.save(run);

        Outcome outcome;
        try {
            outcome = claude.enabled() ? claudeLoop(run) : scripted.run(new ToolContext(requestId, run.id), this::call);
        } catch (RuntimeException e) {
            log.error("Agent run {} failed", run.id, e);
            audit.record(requestId, "SYSTEM", "AGENT_ERROR", "The agent hit an error", e.getMessage(), null);
            call(new ToolContext(requestId, run.id), "escalate_to_human", Map.of(
                    "reason_code", "OTHER",
                    "what_blocked", "The agent run failed: " + e.getMessage(),
                    "suggested_action", "Check the request and retry the agent, or complete it by hand."));
            outcome = Outcome.FAILED;
        }
        run.status = switch (outcome) {
            case WAITING -> "WAITING";
            case DONE -> "DONE";
            case FAILED -> "FAILED";
        };
        run.endedAt = Instant.now();
        runs.save(run);
        return outcome;
    }

    /**
     * Why the agent must not run on a request in this state, or null if it may. A finished request is
     * never restarted, so a stray reply or a repeated POST /run can never buy the same thing twice.
     */
    static String whyNotRunnable(RequestStatus status, List<PurchaseOrder> requestOrders) {
        if (requestOrders.stream().anyMatch(o -> OrderService.PAID_STATUSES.contains(o.status))) {
            return "an order for this request is already paid";
        }
        return switch (status) {
            case ORDER_PLACED, DELIVERED -> "the order is already placed";
            case ESCALATED -> "the request was handed to a person";
            case CANCELLED -> "the request was cancelled";
            case AWAITING_APPROVAL -> requestOrders.stream().anyMatch(o -> "APPROVED".equals(o.status))
                    ? null : "the order is still waiting for manager approval";
            default -> null;
        };
    }

    /** Executes one tool call and stores it as a step. Never throws: errors go back to the model. */
    ToolResult call(ToolContext ctx, String name, Map<String, Object> input) {
        AgentTool tool = tools.get(name);
        ToolResult result;
        if (tool == null) {
            result = ToolResult.error("Unknown tool " + name);
        } else {
            try {
                result = tool.execute(ctx, input == null ? Map.of() : input);
            } catch (RuntimeException e) {
                log.warn("Tool {} failed: {}", name, e.getMessage());
                result = ToolResult.error(name + " failed: " + e.getMessage());
            }
        }
        log.info("Tool {} -> {}{}", name, result.error() ? "ERROR " : result.pause() ? "PAUSE " : "",
                result.reason());
        AgentStep s = new AgentStep();
        s.runId = ctx.runId();
        s.seq = steps.findByRunIdOrderBySeqAsc(ctx.runId()).size() + 1;
        s.toolName = name;
        s.toolInput = Json.write(input);
        s.toolOutput = Json.write(result.forModel());
        s.reason = result.reason();
        steps.save(s);
        return result;
    }

    private Outcome claudeLoop(AgentRun run) {
        ToolContext ctx = new ToolContext(run.requestId, run.id);
        var props = claude.props();
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(props.agentModel())
                .maxTokens(4096)
                .system(AgentPrompt.SYSTEM)
                .addUserMessage(state.build(run.requestId));
        tools.values().forEach(t -> params.addTool(toToolDef(t)));
        // Every amount the agent writes must come from its starting state or a tool result in this run.
        FactCheck facts = new FactCheck();
        facts.learnText(state.build(run.requestId));

        Instant deadline = Instant.now().plus(Duration.ofSeconds(props.maxSeconds()));
        int calls = 0;
        int emptyReplies = 0;
        boolean askedThisRun = false;
        while (true) {
            if (calls >= props.maxSteps() || Instant.now().isAfter(deadline)) {
                call(ctx, "escalate_to_human", Map.of(
                        "reason_code", "OTHER",
                        "what_blocked", "The agent hit its limit of " + props.maxSteps() + " tool calls or "
                                + props.maxSeconds() + " seconds without finishing.",
                        "suggested_action", "Review the decision log and finish the purchase by hand."));
                return Outcome.DONE;
            }

            Message reply;
            try {
                reply = claude.create(params.build());
            } catch (RuntimeException e) {
                // The provider refused or failed after its own retries: finish with the rule-based planner
                // rather than handing a half-done request to a person.
                log.warn("LLM call failed: {}", e.getMessage());
                return fallback(ctx, "The LLM call failed (" + shortError(e) + ")");
            }
            run.inputTokens += reply.usage().inputTokens();
            run.outputTokens += reply.usage().outputTokens();
            runs.save(run);

            String text = reply.content().stream().map(ContentBlock::text).flatMap(java.util.Optional::stream)
                    .map(t -> t.text()).collect(Collectors.joining("\n")).trim();
            List<ToolUseBlock> uses = reply.content().stream().map(ContentBlock::toolUse)
                    .flatMap(java.util.Optional::stream).toList();

            if (uses.isEmpty() && text.isEmpty()) {
                // Nothing usable, e.g. a reasoning model spent every token thinking. Ask once more, then hand over.
                log.warn("LLM returned no text and no tool call (stop {}), attempt {}",
                        reply.stopReason().map(Object::toString).orElse("?"), ++emptyReplies);
                if (emptyReplies < 2) continue;
                return fallback(ctx, "The LLM returned no action twice");
            }
            params.addMessage(reply);
            text = factChecked(run.requestId, facts, text);
            if (uses.isEmpty() && looksLikeEscalation(text)) {
                // The model described a handoff instead of calling the tool: open the ticket for it,
                // so a person is actually asked and the request reaches an end state.
                log.warn("LLM wrote an escalation as text for request {}; opening the ticket itself", run.requestId);
                call(ctx, "escalate_to_human", escalationFromText(text));
                return Outcome.DONE;
            }
            if (uses.isEmpty() && !askedThisRun && intake.get(run.requestId).status == RequestStatus.CLARIFYING) {
                // Still waiting on an answer that was already given: do not leave the request stuck.
                return fallback(ctx, "The LLM stopped without acting on the requester's answer");
            }
            if (uses.isEmpty()) {
                intake.addMessage(run.requestId, "AGENT", text);
                audit.record(run.requestId, "AGENT", "AGENT_SUMMARY", firstLine(text), text, null);
                if (settled(run.requestId)) return Outcome.DONE;
                return fallback(ctx, "The LLM stopped before the request was finished");
            }
            if (!text.isEmpty()) {
                audit.record(run.requestId, "AGENT", "AGENT_THOUGHT", firstLine(text), text, null);
            }

            List<ContentBlockParam> results = new ArrayList<>();
            boolean pause = false;
            boolean finish = false;
            for (ToolUseBlock use : uses) {
                calls++;
                @SuppressWarnings("unchecked")
                Map<String, Object> input = use._input().convert(Map.class);
                ToolResult r = call(ctx, use.name(), input);
                askedThisRun |= "ask_requester".equals(use.name());
                facts.learn(r.forModel());
                results.add(ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
                        .toolUseId(use.id())
                        .content(Json.write(r.forModel()))
                        .isError(r.error())
                        .build()));
                pause |= r.pause();
                finish |= r.finish();
            }
            if (pause) return Outcome.WAITING;
            if (finish) return Outcome.DONE;
            params.addUserMessageOfContentBlockParams(results);
        }
    }

    private static final java.util.regex.Pattern ESCALATION_TEXT = java.util.regex.Pattern.compile(
            "escalat|hand(ed|ing)? (this |it )?(over|off) to a (human|person)|needs? (a )?human|human review",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final List<String> REASON_CODES = List.of("POLICY_BLOCK", "UNVETTED_VENDOR", "OVER_BUDGET",
            "PAYMENT_FAILED", "UNCLEAR_REQUEST", "SUPPLIER_TERMS");

    static boolean looksLikeEscalation(String text) {
        return text != null && ESCALATION_TEXT.matcher(text).find();
    }

    /** Builds escalate_to_human input from a handoff the model wrote as prose. */
    static Map<String, Object> escalationFromText(String text) {
        String upper = text.toUpperCase();
        String code = REASON_CODES.stream().filter(upper::contains).findFirst().orElse("OTHER");
        String plain = text.replaceAll("[*_`#>]", "").replaceAll("\\n{3,}", "\n\n").trim();
        String suggested = "Review the request and decide: send it back to the agent with guidance, or cancel it.";
        var m = java.util.regex.Pattern.compile("(?is)suggested (action|next step)s?\\s*:?\\s*(.+?)(\\n\\s*\\n|$)")
                .matcher(plain);
        if (m.find()) suggested = m.group(2).trim();
        return Map.of("reason_code", code,
                "what_blocked", plain.length() > 1500 ? plain.substring(0, 1500) + "…" : plain,
                "suggested_action", suggested.length() > 500 ? suggested.substring(0, 500) + "…" : suggested);
    }

    /** Withholds amounts the agent cannot back with data, and logs that it did. */
    private String factChecked(Long requestId, FactCheck facts, String text) {
        FactCheck.Result fc = facts.check(text);
        if (fc.clean()) return text;
        log.warn("Fact check withheld {} from the agent's text for request {}", fc.unsupported(), requestId);
        audit.record(requestId, "SYSTEM", "FACT_CHECK",
                "Fact check: withheld " + fc.unsupported().size() + " amount" + (fc.unsupported().size() == 1 ? "" : "s")
                        + " the agent wrote that no tool returned",
                "Not found in any quote, offer, order or budget in this run: " + String.join(", ", fc.unsupported())
                        + ". The figures in the decision log come from the tools, not from the model's text.",
                Map.of("unsupported", fc.unsupported()));
        return fc.text();
    }

    /** True when the request is paid, escalated, cancelled, or waiting on a person. */
    private boolean settled(Long requestId) {
        RequestStatus status = intake.get(requestId).status;
        if (status == RequestStatus.CLARIFYING) return true;
        return whyNotRunnable(status, orders.forRequest(requestId)) != null;
    }

    /** The LLM stopped without finishing: the rule-based planner completes the request from its current state. */
    private Outcome fallback(ToolContext ctx, String why) {
        log.warn("{} for request {}; the scripted planner takes over", why, ctx.requestId());
        audit.record(ctx.requestId(), "SYSTEM", "AGENT_FALLBACK",
                why + ". The rule-based planner is finishing the request.", null, null);
        return scripted.run(ctx, this::call);
    }

    private static Tool toToolDef(AgentTool t) {
        Tool.InputSchema.Properties.Builder props = Tool.InputSchema.Properties.builder();
        t.properties().forEach((k, v) -> props.putAdditionalProperty(k, JsonValue.from(v)));
        return Tool.builder()
                .name(t.name())
                .description(t.description())
                .inputSchema(Tool.InputSchema.builder().properties(props.build()).required(t.required()).build())
                .build();
    }

    private static String shortError(RuntimeException e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return m.length() > 120 ? m.substring(0, 120) + "…" : m;
    }

    private static String firstLine(String text) {
        String line = text.lines().findFirst().orElse(text);
        return line.length() > 200 ? line.substring(0, 197) + "..." : line;
    }

    /** Used by the scripted agent to call tools by name. */
    @FunctionalInterface
    public interface ToolCaller {
        ToolResult call(ToolContext ctx, String name, Map<String, Object> input);
    }
}
