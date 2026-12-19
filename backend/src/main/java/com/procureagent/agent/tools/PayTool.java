package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.approval.ApprovalService;
import com.procureagent.common.Money;
import com.procureagent.common.PolicyViolationException;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.RequestStatus;
import com.procureagent.order.OrderService;
import com.procureagent.order.PurchaseOrder;
import com.procureagent.payment.Payment;
import com.procureagent.payment.PaymentService;
import com.procureagent.payment.VirtualCard;
import com.procureagent.policy.PolicyDecision;
import com.procureagent.policy.PolicyDecision.Outcome;
import com.procureagent.policy.PolicyService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Pays for an order with a single-use card capped at the order total + 2%.
 * Re-runs the policy check itself first, so the model can never skip it.
 */
@Component
public class PayTool implements AgentTool {
    private final OrderService orders;
    private final PolicyService policy;
    private final OrderDrafts drafts;
    private final ApprovalService approvals;
    private final PaymentService payments;
    private final IntakeService intake;

    public PayTool(OrderService orders, PolicyService policy, OrderDrafts drafts, ApprovalService approvals,
                   PaymentService payments, IntakeService intake) {
        this.orders = orders;
        this.policy = policy;
        this.drafts = drafts;
        this.approvals = approvals;
        this.payments = payments;
        this.intake = intake;
    }

    @Override
    public String name() {
        return "pay";
    }

    @Override
    public String description() {
        return "Pay for an order that passed policy (or was approved by a manager). Issues a single-use virtual "
                + "card capped at the order total + 2% and charges the order total.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("order_id", Inputs.prop("integer", "Order to pay"));
    }

    @Override
    public List<String> required() {
        return List.of("order_id");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        PurchaseOrder o = orders.get(Inputs.lng(in, "order_id"));
        if (!o.requestId.equals(ctx.requestId())) return ToolResult.error("Order belongs to another request");
        if (OrderService.PAID_STATUSES.contains(o.status)) {
            // A retried pay call is not a failure: report the existing payment instead of paying again.
            return ToolResult.ok("Order " + o.poNumber + " is already paid; nothing more to pay", Map.of(
                    "poNumber", String.valueOf(o.poNumber), "status", o.status, "alreadyPaid", true));
        }

        PolicyDecision d = policy.check(drafts.of(o.id), "Policy re-checked before payment");
        if (d.outcome() == Outcome.BLOCK) {
            return ToolResult.error("Policy blocks this payment: " + d.summary() + ". Escalate to a human.");
        }
        if (d.outcome() == Outcome.NEEDS_APPROVAL && !approvals.isApproved(o.id)) {
            return ToolResult.error("This order needs manager approval first: " + d.summary());
        }

        intake.setStatus(ctx.requestId(), RequestStatus.PAYING);
        try {
            VirtualCard card = payments.issueCard(o.id, PaymentService.maxCap(o.totalPaise));
            Payment p = payments.charge(card.id, o.totalPaise, "order-" + o.id + "-charge");
            if (!"CAPTURED".equals(p.status)) {
                return ToolResult.error("Payment declined: " + p.declineReason);
            }
            PurchaseOrder paid = orders.get(o.id);
            return ToolResult.ok("Paid " + Money.inr(p.amountPaise) + " with card ending " + card.last4
                    + " (cap " + Money.inr(card.capPaise) + ")", Map.of(
                    "paymentId", p.id, "poNumber", paid.poNumber, "status", paid.status));
        } catch (PolicyViolationException e) {
            return ToolResult.error(e.getMessage());
        }
    }
}
