package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Product;
import com.procureagent.common.Money;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Browses the supplier catalogs. */
@Component
public class SearchCatalogTool implements AgentTool {
    private final CatalogService catalog;

    public SearchCatalogTool(CatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public String name() {
        return "search_catalog";
    }

    @Override
    public String description() {
        return "Search supplier catalogs by category and optional text. Use it to see what exists before quoting.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of(
                "category", Map.of("type", "string", "enum", ParseRequestTool.CATEGORIES),
                "query", Inputs.prop("string", "Optional text to match in product names"));
    }

    @Override
    public List<String> required() {
        return List.of("category");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        List<Product> found = catalog.search(Inputs.str(in, "category"), Inputs.str(in, "query"));
        List<Map<String, Object>> items = found.stream().limit(25).map(p -> Map.<String, Object>of(
                "productId", p.id, "supplierId", p.supplierId, "sku", p.sku, "name", p.name,
                "unitPrice", Money.inr(p.unitPricePaise), "stock", p.stock, "specs", p.specs)).toList();
        return ToolResult.ok("Found " + found.size() + " products", Map.of("products", items));
    }
}
