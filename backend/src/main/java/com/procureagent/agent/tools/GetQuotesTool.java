package com.procureagent.agent.tools;

import com.procureagent.crustdata.SupplierDiscovery;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Quote;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.PurchaseRequest;
import com.procureagent.intake.RequestStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Gets a quote from every supplier with a matching product, scored with fixed weights. */
@Component
public class GetQuotesTool implements AgentTool {
    private final CatalogService catalog;
    private final IntakeService intake;
    private final SupplierDiscovery discovery;

    public GetQuotesTool(CatalogService catalog, IntakeService intake, SupplierDiscovery discovery) {
        this.catalog = catalog;
        this.intake = intake;
        this.discovery = discovery;
    }

    @Override
    public String name() {
        return "get_quotes";
    }

    @Override
    public String description() {
        return "Get quotes from all suppliers for the cheapest product meeting the requirements, scored on "
                + "price 40%, delivery 25%, rating 20%, policy fit 15%. Uses the deadline from parse_request. "
                + "Also finds real suppliers on Crustdata, verifies them, and prices their quotes from live market listings.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of(
                "category", Map.of("type", "string", "enum", ParseRequestTool.CATEGORIES),
                "qty", Inputs.prop("integer", "Number of units"),
                "requirements", Map.of("type", "object", "description", "Minimum specs, as in parse_request"));
    }

    @Override
    public List<String> required() {
        return List.of("category", "qty");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        PurchaseRequest r = intake.get(ctx.requestId());
        intake.setStatus(r.id, RequestStatus.SOURCING);
        // Find and verify real suppliers on Crustdata first; on any failure this falls back to the catalog.
        discovery.discover(r.id, Inputs.str(in, "category"), Inputs.map(in, "requirements"));
        List<Quote> quotes = catalog.buildQuotes(r.id, Inputs.str(in, "category"), Inputs.map(in, "requirements"),
                Inputs.integer(in, "qty", 1), r.neededBy);
        if (quotes.isEmpty()) {
            return ToolResult.ok("No supplier has a product that meets these requirements", Map.of("quotes", List.of()));
        }
        return ToolResult.ok(quotes.get(0).reason, Map.of("quotes", QuoteViews.of(quotes, catalog)));
    }
}
