package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.escalation.EscalationService;
import com.procureagent.escalation.EscalationTicket;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Hands the request to a human with a brief, and ends the run. */
@Component
public class EscalateTool implements AgentTool {
    private final EscalationService escalations;

    public EscalateTool(EscalationService escalations) {
        this.escalations = escalations;
    }

    @Override
    public String name() {
        return "escalate_to_human";
    }

    @Override
    public String description() {
        return "Hand the request to a human when a compliant decision cannot be made: policy BLOCK, unvetted "
                + "vendor, nothing within budget, a payment failure, or a supplier asking for terms outside policy. "
                + "This ends your run.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of(
                "reason_code", Map.of("type", "string", "enum", List.of("POLICY_BLOCK", "UNVETTED_VENDOR",
                        "OVER_BUDGET", "PAYMENT_FAILED", "UNCLEAR_REQUEST", "SUPPLIER_TERMS", "OTHER")),
                "what_blocked", Inputs.prop("string", "Exactly what stopped you, citing the rule or event"),
                "suggested_action", Inputs.prop("string", "What a person should do next"));
    }

    @Override
    public List<String> required() {
        return List.of("reason_code", "what_blocked", "suggested_action");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        EscalationTicket t = escalations.open(ctx.requestId(), Inputs.str(in, "reason_code"),
                Inputs.str(in, "what_blocked"), Inputs.str(in, "suggested_action"));
        return ToolResult.finish("Escalated to a human (ticket " + t.id + ")", Map.of("ticketId", t.id));
    }
}
