package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.audit.AuditService;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.RequestStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Asks the requester one clarifying question and pauses until they answer. */
@Component
public class AskRequesterTool implements AgentTool {
    private final IntakeService intake;
    private final AuditService audit;

    public AskRequesterTool(IntakeService intake, AuditService audit) {
        this.intake = intake;
        this.audit = audit;
    }

    @Override
    public String name() {
        return "ask_requester";
    }

    @Override
    public String description() {
        return "Ask the requester ONE clarifying question when a required detail is missing. The run pauses "
                + "until they answer. Do not ask about things you can reasonably assume.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("question", Inputs.prop("string", "The question, in one or two sentences"));
    }

    @Override
    public List<String> required() {
        return List.of("question");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        String q = Inputs.str(in, "question");
        intake.addMessage(ctx.requestId(), "AGENT", q);
        intake.setStatus(ctx.requestId(), RequestStatus.CLARIFYING);
        audit.record(ctx.requestId(), "AGENT", "QUESTION_ASKED", "Asked the requester: " + q, null, null);
        return ToolResult.pause("Waiting for the requester to answer", Map.of("asked", q));
    }
}
