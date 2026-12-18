package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.approval.ApprovalService;
import com.procureagent.approval.ApprovalTask;
import com.procureagent.intake.IntakeService;
import com.procureagent.order.OrderService;
import com.procureagent.policy.PolicyDecision.Outcome;
import com.procureagent.policy.PolicyService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Sends an order that needs approval to the requester's manager and pauses. */
@Component
public class RequestApprovalTool implements AgentTool {
    private final ApprovalService approvals;
    private final IntakeService intake;
    private final OrderService orders;
    private final PolicyService policy;

    public RequestApprovalTool(ApprovalService approvals, IntakeService intake, OrderService orders,
                               PolicyService policy) {
        this.approvals = approvals;
        this.intake = intake;
        this.orders = orders;
        this.policy = policy;
    }

    @Override
    public String name() {
        return "request_approval";
    }

    @Override
    public String description() {
        return "Ask the requester's manager to approve an order whose policy check returned NEEDS_APPROVAL. "
                + "The run pauses until the manager decides. Never use this for BLOCK; escalate instead.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of(
                "order_id", Inputs.prop("integer", "Order from check_policy"),
                "justification", Inputs.prop("string", "Why this supplier and price, in 1 to 3 sentences"));
    }

    @Override
    public List<String> required() {
        return List.of("order_id", "justification");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        Long orderId = Inputs.lng(in, "order_id");
        if (!orders.get(orderId).requestId.equals(ctx.requestId())) return ToolResult.error("Wrong request");
        var check = policy.latestCheck(orderId);
        if (check.isEmpty() || check.get().decision != Outcome.NEEDS_APPROVAL) {
            return ToolResult.error("Only orders whose policy check is NEEDS_APPROVAL can go for approval");
        }
        ApprovalTask t = approvals.request(orderId, intake.get(ctx.requestId()).requesterId,
                Inputs.str(in, "justification"));
        return ToolResult.pause("Sent to " + approvals.user(t.approverId).name + " for approval",
                Map.of("approvalId", t.id));
    }
}
