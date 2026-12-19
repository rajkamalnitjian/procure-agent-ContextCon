package com.procureagent.catalog;

import com.procureagent.audit.AuditService;
import com.procureagent.common.Json;
import com.procureagent.common.Money;
import com.procureagent.common.NotFoundException;
import com.procureagent.mail.SupplierMailer;
import org.springframework.stereotype.Service;

import static com.procureagent.mail.MailTemplates.facts;
import static com.procureagent.mail.MailTemplates.para;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Owns suppliers, products and quotes. Builds and scores quotes for a request. */
@Service
public class CatalogService {
    /** Extra days when a supplier must restock before shipping. */
    static final int BACKORDER_DAYS = 7;

    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final QuoteRepository quotes;
    private final AuditService audit;
    private final SupplierMailer mailer;

    public CatalogService(SupplierRepository suppliers, ProductRepository products, QuoteRepository quotes,
                          AuditService audit, SupplierMailer mailer) {
        this.suppliers = suppliers;
        this.products = products;
        this.quotes = quotes;
        this.audit = audit;
        this.mailer = mailer;
    }

    public List<Supplier> suppliers() {
        return suppliers.findAll();
    }

    public Supplier supplier(Long id) {
        return suppliers.findById(id).orElseThrow(() -> new NotFoundException("Supplier", id));
    }

    public Product product(Long id) {
        return products.findById(id).orElseThrow(() -> new NotFoundException("Product", id));
    }

    public Quote quote(Long id) {
        return quotes.findById(id).orElseThrow(() -> new NotFoundException("Quote", id));
    }

    /** The request's current quotes, best first. Quotes replaced by a later get_quotes call are left out. */
    public List<Quote> quotesFor(Long requestId) {
        return quotes.findByRequestIdAndSupersededFalseOrderByScoreDesc(requestId);
    }

    /**
     * How many different approved vendors quoted on the request. This is what the three-quote rule counts:
     * repeating get_quotes cannot inflate it, and an unvetted vendor is not a real comparison.
     */
    public int approvedSuppliersQuoted(Long requestId) {
        return (int) quotesFor(requestId).stream().map(q -> supplier(q.supplierId))
                .filter(s -> s.approved && s.kycDone).map(s -> s.id).distinct().count();
    }

    public List<Product> search(String category, String query) {
        return products.search(blankToNull(category), blankToNull(query));
    }

    /**
     * Finds the cheapest matching product at each supplier, turns them into quotes and scores them.
     * requirements holds minimum numeric specs (ram_gb: 16) or exact text specs (os: "Windows 11 Pro").
     */
    @Transactional
    public List<Quote> buildQuotes(Long requestId, String category, Map<String, Object> requirements, int qty,
                                   LocalDate neededBy) {
        Integer daysAvailable = neededBy == null ? null
                : (int) ChronoUnit.DAYS.between(LocalDate.now(), neededBy);

        Map<Long, Product> bestPerSupplier = new HashMap<>();
        for (Product p : products.findByCategory(category)) {
            if (!matches(p, requirements)) continue;
            bestPerSupplier.merge(p.supplierId, p,
                    (a, b) -> a.unitPricePaise <= b.unitPricePaise ? a : b);
        }

        List<SupplierScorer.Candidate> candidates = new ArrayList<>();
        Map<String, Product> byKey = new HashMap<>();
        Map<String, Supplier> supplierByKey = new HashMap<>();
        for (Product p : bestPerSupplier.values()) {
            Supplier s = supplier(p.supplierId);
            int lead = s.avgLeadDays + (p.stock < qty ? BACKORDER_DAYS : 0);
            String key = String.valueOf(p.id);
            candidates.add(new SupplierScorer.Candidate(key, s.name, p.unitPricePaise * qty, lead,
                    s.rating.doubleValue(), s.approved && s.kycDone,
                    s.paymentTerms.toLowerCase().contains("100% advance"), daysAvailable));
            byKey.put(key, p);
            supplierByKey.put(key, s);
        }

        List<SupplierScorer.Scored> scored = SupplierScorer.score(candidates);
        if (!scored.isEmpty()) {
            // Replace the earlier quotes. Kept when nothing matched, so a bad retry does not wipe good quotes.
            for (Quote old : quotesFor(requestId)) {
                old.superseded = true;
                old.winner = false;
                quotes.save(old);
            }
        }
        List<Quote> saved = new ArrayList<>();
        for (int i = 0; i < scored.size(); i++) {
            SupplierScorer.Scored sc = scored.get(i);
            Product p = byKey.get(sc.candidate().key());
            Supplier s = supplierByKey.get(sc.candidate().key());
            Quote q = new Quote();
            q.requestId = requestId;
            q.supplierId = s.id;
            q.productId = p.id;
            q.qty = qty;
            q.totalPaise = sc.candidate().totalPaise();
            q.leadDays = sc.candidate().leadDays();
            q.warrantyMonths = ((Number) Json.readMap(p.specs).getOrDefault("warranty_months", 12)).intValue();
            q.score = BigDecimal.valueOf(sc.score());
            q.scoreBreakdown = Json.write(sc.breakdown());
            q.winner = i == 0;
            q.reason = explain(sc, i == 0, scored);
            if ("CRUSTDATA".equals(s.source) && s.verificationNote != null) {
                q.reason += " " + s.verificationNote + ". Quote simulated from the live market price.";
            }
            saved.add(quotes.save(q));
            emailRfqAndQuote(q, s, p, neededBy);
        }

        if (!saved.isEmpty()) {
            Quote w = saved.get(0);
            audit.record(requestId, "AGENT", "SUPPLIERS_SCORED",
                    "Scored " + saved.size() + " suppliers; best is " + supplier(w.supplierId).name
                            + " at " + Money.inr(w.totalPaise),
                    w.reason, Map.of("quoteIds", saved.stream().map(q -> q.id).toList()));
        }
        return saved;
    }

    /** The RFQ the agent sends each supplier, and that supplier's quotation in reply. */
    private void emailRfqAndQuote(Quote q, Supplier s, Product p, LocalDate neededBy) {
        if (!mailer.enabled()) return;
        String ref = "[PR-" + q.requestId + "] ";
        mailer.toSupplier(s.name, s.contactEmail, ref + "Request for quotation: " + q.qty + " x " + p.name,
                para("Hello " + s.name + " team,\n\nPlease quote your best price for the item below.")
                        + facts(List.of(
                        new String[]{"Item", p.name + " (" + p.sku + ")"},
                        new String[]{"Quantity", String.valueOf(q.qty)},
                        new String[]{"Needed by", neededBy == null ? "As soon as possible" : neededBy.toString()},
                        new String[]{"Payment", "Single-use virtual card"}))
                        + para("Regards,\nAcme Procurement Agent"));
        mailer.fromSupplier(s.name, s.contactEmail, "Re: " + ref + "Request for quotation: " + q.qty + " x " + p.name,
                para("Thank you for your enquiry. Our quotation is below.")
                        + facts(List.of(
                        new String[]{"Item", p.name + " (" + p.sku + ")"},
                        new String[]{"Unit price", Money.inr(p.unitPricePaise)},
                        new String[]{"Quantity", String.valueOf(q.qty)},
                        new String[]{"Total", Money.inr(q.totalPaise)},
                        new String[]{"Delivery", q.leadDays + " days"},
                        new String[]{"Warranty", q.warrantyMonths + " months"},
                        new String[]{"Payment terms", s.paymentTerms}))
                        + para("Regards,\n" + s.name));
    }

    private static String explain(SupplierScorer.Scored sc, boolean winner, List<SupplierScorer.Scored> all) {
        var c = sc.candidate();
        var b = sc.breakdown();
        StringBuilder sb = new StringBuilder();
        sb.append(winner ? "Best overall score " : "Score ").append(sc.score()).append(": ");
        sb.append(Money.inr(c.totalPaise())).append(" (price ").append(b.get("price")).append("), ");
        sb.append(c.leadDays()).append(" days (delivery ").append(b.get("delivery")).append("), ");
        sb.append("rating ").append(c.rating()).append(".");
        if (sc.missesDeadline()) sb.append(" Misses the requested delivery date.");
        if (!c.approvedVendor()) sb.append(" Not an approved vendor, so it cannot be paid without a human.");
        if (c.fullAdvance()) sb.append(" Asks for 100% advance payment.");
        if (winner && all.size() > 1) {
            var cheapest = all.stream().min(Comparator.comparingLong(s -> s.candidate().totalPaise())).orElseThrow();
            if (cheapest != sc) {
                sb.append(" Chosen over the cheapest offer (").append(cheapest.candidate().supplierName())
                        .append(", ").append(Money.inr(cheapest.candidate().totalPaise())).append(") because ")
                        .append(cheapest.missesDeadline() ? "that one misses the deadline."
                                : !cheapest.candidate().approvedVendor() ? "that vendor is not approved."
                                : "delivery, rating and policy fit outweigh the price gap.");
            }
        }
        return sb.toString();
    }

    public static boolean matches(Product p, Map<String, Object> requirements) {
        if (requirements == null || requirements.isEmpty()) return true;
        Map<String, Object> specs = Json.readMap(p.specs);
        for (var req : requirements.entrySet()) {
            // "item" names the kind of product within a category, e.g. chair vs desk in FURNITURE
            Object have = "item".equals(req.getKey()) ? p.name : specs.get(req.getKey());
            Object want = req.getValue();
            if (want == null) continue;
            if (have == null) return false;
            if (want instanceof Number w && have instanceof Number h) {
                if (h.doubleValue() < w.doubleValue()) return false;
            } else if (!String.valueOf(have).toLowerCase().contains(String.valueOf(want).toLowerCase())) {
                return false;
            }
        }
        return true;
    }

    private static String blankToNull(String s) {
        return Optional.ofNullable(s).filter(v -> !v.isBlank()).orElse(null);
    }
}
