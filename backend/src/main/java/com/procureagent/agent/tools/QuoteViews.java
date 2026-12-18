package com.procureagent.agent.tools;

import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Quote;
import com.procureagent.catalog.Supplier;
import com.procureagent.common.Money;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Compact quote summaries for the model. */
final class QuoteViews {
    private QuoteViews() {}

    static List<Map<String, Object>> of(List<Quote> quotes, CatalogService catalog) {
        return quotes.stream().map(q -> {
            Supplier s = catalog.supplier(q.supplierId);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("quoteId", q.id);
            m.put("supplier", s.name);
            m.put("approvedVendor", s.approved && s.kycDone);
            m.put("paymentTerms", s.paymentTerms);
            m.put("product", catalog.product(q.productId).name);
            m.put("total", Money.inr(q.totalPaise));
            m.put("totalInr", q.totalPaise / 100);
            m.put("leadDays", q.leadDays);
            m.put("score", q.score);
            m.put("winner", q.winner);
            m.put("reason", q.reason);
            return m;
        }).toList();
    }
}
