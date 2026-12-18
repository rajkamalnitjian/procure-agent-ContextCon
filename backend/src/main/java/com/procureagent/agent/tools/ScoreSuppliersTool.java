package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Quote;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Returns the current ranking of quotes for this request with the score breakdown. */
@Component
public class ScoreSuppliersTool implements AgentTool {
    private final CatalogService catalog;

    public ScoreSuppliersTool(CatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public String name() {
        return "score_suppliers";
    }

    @Override
    public String description() {
        return "Show the ranked quotes for this request with score breakdowns and the reason for each score.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of();
    }

    @Override
    public List<String> required() {
        return List.of();
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        List<Quote> quotes = catalog.quotesFor(ctx.requestId());
        if (quotes.isEmpty()) return ToolResult.error("No quotes yet; call get_quotes first");
        return ToolResult.ok(quotes.get(0).reason, Map.of("ranking", QuoteViews.of(quotes, catalog)));
    }
}
