package com.procureagent.agent;

import com.procureagent.agent.AgentOrchestrator.Outcome;
import com.procureagent.agent.AgentOrchestrator.ToolCaller;
import com.procureagent.audit.AuditService;
import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Quote;
import com.procureagent.common.Json;
import com.procureagent.common.Money;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.PurchaseRequest;
import com.procureagent.intake.RequestStatus;
import com.procureagent.order.OrderService;
import com.procureagent.order.PurchaseOrder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A fixed plan that calls the same tools as the Claude agent. It runs when no API key is set,
 * so the full flow works offline, in tests, and as a fallback on demo day.
 */
@Component
public class ScriptedAgent {
    /** Opening offer: this much below the quote, with upfront payment. */
    static final double OPENING_DISCOUNT = 0.08;

    private final IntakeService intake;
    private final CatalogService catalog;
    private final OrderService orders;
    private final AuditService audit;

    public ScriptedAgent(IntakeService intake, CatalogService catalog, OrderService orders, AuditService audit) {
        this.intake = intake;
        this.catalog = catalog;
        this.orders = orders;
        this.audit = audit;
    }

    public Outcome run(ToolContext ctx, ToolCaller tools) {
        PurchaseRequest r = intake.get(ctx.requestId());

        // Resume after a manager approved an order.
        for (PurchaseOrder o : orders.forRequest(r.id)) {
            if ("APPROVED".equals(o.status)) return pay(ctx, tools, o.id);
        }

        Map<String, Object> spec;
        if (r.parsedSpec == null || r.status == RequestStatus.CLARIFYING) {
            String allText = intake.messages(r.id).stream().filter(m -> "USER".equals(m.sender))
                    .map(m -> m.body).collect(Collectors.joining(". "));
            spec = ScriptedParser.parse(allText, LocalDate.now());
            tools.call(ctx, "parse_request", spec);
        } else {
            spec = Json.readMap(r.parsedSpec);
        }
        if (spec.get("category") == null) {
            tools.call(ctx, "ask_requester", Map.of("question",
                    "What kind of item do you need: laptops, monitors, furniture, servers, network gear, "
                            + "peripherals, cloud credits or software?"));
            return Outcome.WAITING;
        }

        List<Quote> quotes = catalog.quotesFor(r.id);
        if (quotes.isEmpty()) {
            Map<String, Object> q = new LinkedHashMap<>();
            q.put("category", spec.get("category"));
            q.put("qty", spec.getOrDefault("qty", 1));
            q.put("requirements", spec.getOrDefault("requirements", Map.of()));
            tools.call(ctx, "get_quotes", q);
            quotes = catalog.quotesFor(r.id);
        }
        if (quotes.isEmpty()) {
            tools.call(ctx, "escalate_to_human", Map.of(
                    "reason_code", "OTHER",
                    "what_blocked", "No supplier sells a product that meets the requested specs.",
                    "suggested_action", "Relax the specs or add a supplier who stocks this item."));
            return Outcome.DONE;
        }
        Quote winner = quotes.get(0);

        long offerInr = Math.round(winner.totalPaise / 100.0 * (1 - OPENING_DISCOUNT));
        ToolResult offer = tools.call(ctx, "negotiate", Map.of("quote_id", winner.id, "action", "offer",
                "offer_inr", offerInr, "pay_upfront", true,
                "message", "We can pay upfront by card today. Can you do " + Money.inr(Money.rupees(offerInr)) + "?"));
        if (!"AGREED".equals(offer.data().get("status"))) {
            tools.call(ctx, "negotiate", Map.of("quote_id", winner.id, "action", "accept"));
        }

        ToolResult check = tools.call(ctx, "check_policy", Map.of("quote_id", winner.id));
        if (check.error()) return escalate(ctx, tools, "OTHER", check.reason());
        Long orderId = ((Number) check.data().get("orderId")).longValue();
        return switch (String.valueOf(check.data().get("decision"))) {
            case "PASS" -> pay(ctx, tools, orderId);
            case "NEEDS_APPROVAL" -> {
                tools.call(ctx, "request_approval", Map.of("order_id", orderId, "justification",
                        "Best overall quote: " + winner.reason));
                yield Outcome.WAITING;
            }
            default -> escalate(ctx, tools, "POLICY_BLOCK", check.reason());
        };
    }

    private Outcome pay(ToolContext ctx, ToolCaller tools, Long orderId) {
        ToolResult paid = tools.call(ctx, "pay", Map.of("order_id", orderId));
        if (paid.error()) return escalate(ctx, tools, "PAYMENT_FAILED", paid.reason());
        String summary = "Done. " + paid.reason() + ". Order " + paid.data().get("poNumber")
                + " is placed and I'll track delivery.";
        intake.addMessage(ctx.requestId(), "AGENT", summary);
        audit.record(ctx.requestId(), "AGENT", "AGENT_SUMMARY", summary, null, null);
        return Outcome.DONE;
    }

    private Outcome escalate(ToolContext ctx, ToolCaller tools, String code, String why) {
        tools.call(ctx, "escalate_to_human", Map.of("reason_code", code, "what_blocked", why,
                "suggested_action", "Review the blocked rule; either approve an exception, onboard the vendor, "
                        + "or pick another supplier."));
        return Outcome.DONE;
    }
}
