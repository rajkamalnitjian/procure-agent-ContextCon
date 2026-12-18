package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.audit.AuditService;
import com.procureagent.common.Json;
import com.procureagent.common.Money;
import com.procureagent.intake.IntakeService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Saves the structured spec the agent extracted from the free-text request. */
@Component
public class ParseRequestTool implements AgentTool {
    public static final List<String> CATEGORIES = List.of(
            "LAPTOP", "MONITOR", "FURNITURE", "PERIPHERAL", "SERVER", "NETWORK", "CLOUD", "SOFTWARE");

    private final IntakeService intake;
    private final AuditService audit;

    public ParseRequestTool(IntakeService intake, AuditService audit) {
        this.intake = intake;
        this.audit = audit;
    }

    @Override
    public String name() {
        return "parse_request";
    }

    @Override
    public String description() {
        return "Save the structured purchase spec you extracted from the request. Call this first. "
                + "List any field you could not determine in missing_fields.";
    }

    @Override
    public Map<String, Object> properties() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("category", Map.of("type", "string", "enum", CATEGORIES, "description", "Catalog category"));
        p.put("qty", Inputs.prop("integer", "Number of units"));
        p.put("requirements", Map.of("type", "object", "description",
                "Minimum specs, e.g. {\"ram_gb\": 16, \"storage_gb\": 512, \"os\": \"Windows\"}"));
        p.put("budget_inr", Inputs.prop("integer", "Total budget in rupees, if stated"));
        p.put("needed_by", Inputs.prop("string", "Delivery deadline as YYYY-MM-DD, if stated"));
        p.put("missing_fields", Map.of("type", "array", "items", Map.of("type", "string"),
                "description", "Required fields that are missing or ambiguous"));
        p.put("summary", Inputs.prop("string", "One-line summary of what is being bought"));
        return p;
    }

    @Override
    public List<String> required() {
        return List.of("category", "qty", "summary");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        Long budgetInr = Inputs.lng(in, "budget_inr");
        String neededBy = Inputs.str(in, "needed_by");
        LocalDate date = null;
        if (neededBy != null && !neededBy.isBlank()) {
            try {
                date = LocalDate.parse(neededBy);
            } catch (RuntimeException e) {
                return ToolResult.error("needed_by must be YYYY-MM-DD, got " + neededBy);
            }
        }
        intake.updateSpec(ctx.requestId(), Json.write(in), budgetInr == null ? null : Money.rupees(budgetInr), date);
        String reason = "Understood the request as: " + Inputs.str(in, "summary")
                + (budgetInr == null ? "" : ", budget " + Money.inr(Money.rupees(budgetInr)))
                + (date == null ? "" : ", needed by " + date);
        audit.record(ctx.requestId(), "AGENT", "REQUEST_PARSED", "Parsed the request", reason, in);
        return ToolResult.ok(reason, Map.of("saved", true));
    }
}
