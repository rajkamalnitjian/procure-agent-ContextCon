package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Quote;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.RequestStatus;
import com.procureagent.negotiation.NegotiationRepository;
import com.procureagent.order.OrderService;
import com.procureagent.order.PurchaseOrder;
import com.procureagent.policy.PolicyDecision;
import com.procureagent.policy.PolicyService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Turns a chosen quote into a draft order and runs the policy engine on it. */
@Component
public class CheckPolicyTool implements AgentTool {
    private final CatalogService catalog;
    private final NegotiationRepository negotiations;
    private final OrderService orders;
    private final PolicyService policy;
    private final OrderDrafts drafts;
    private final IntakeService intake;

    public CheckPolicyTool(CatalogService catalog, NegotiationRepository negotiations, OrderService orders,
                           PolicyService policy, OrderDrafts drafts, IntakeService intake) {
        this.catalog = catalog;
        this.negotiations = negotiations;
        this.orders = orders;
        this.policy = policy;
        this.drafts = drafts;
        this.intake = intake;
    }

    @Override
    public String name() {
        return "check_policy";
    }

    @Override
    public String description() {
        return "Create a draft order from a quote (at the negotiated price if a deal was agreed) and check it "
                + "against company spending policy. Returns PASS, NEEDS_APPROVAL or BLOCK with a result per rule. "
                + "You must call this before pay.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("quote_id", Inputs.prop("integer", "The quote you want to buy"));
    }

    @Override
    public List<String> required() {
        return List.of("quote_id");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        Quote q = catalog.quote(Inputs.lng(in, "quote_id"));
        if (!q.requestId.equals(ctx.requestId())) return ToolResult.error("Quote belongs to another request");
        long total = negotiations.findByRequestId(ctx.requestId()).stream()
                .filter(n -> n.quoteId.equals(q.id) && "AGREED".equals(n.status))
                .map(n -> n.finalPaise).findFirst().orElse(q.totalPaise);

        intake.setStatus(ctx.requestId(), RequestStatus.POLICY_CHECK);
        PurchaseOrder order = orders.createDraft(ctx.requestId(), q.supplierId, q.productId, q.qty, total);
        PolicyDecision d = policy.check(drafts.of(order.id));
        return ToolResult.ok(d.summary(), Map.of(
                "orderId", order.id,
                "decision", d.outcome().name(),
                "rules", d.results()));
    }
}
