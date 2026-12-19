package com.procureagent.crustdata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.procureagent.audit.AuditService;
import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Product;
import com.procureagent.catalog.ProductRepository;
import com.procureagent.catalog.Supplier;
import com.procureagent.catalog.SupplierRepository;
import com.procureagent.common.Json;
import com.procureagent.common.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds real suppliers for a request through Crustdata, checks each one, and prices their quotes from
 * the live market. Verified companies become suppliers next to the catalog vendors, so scoring,
 * negotiation, policy and payment work on them unchanged. Any Crustdata failure falls back to the
 * catalog: discovery never stops a purchase.
 */
@Service
public class SupplierDiscovery {
    private static final Logger log = LoggerFactory.getLogger(SupplierDiscovery.class);
    private static final int MAX_COMPANIES = 6;
    private static final int MAX_VERIFIED = 3;
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("d MMM HH:mm").withZone(ZoneId.of("Asia/Kolkata"));

    /** How each verified supplier quotes against the market price: persona, price factor, lead days. */
    private record Persona(String personality, double factor, int leadDays) {}

    private static final List<Persona> PERSONAS = List.of(
            new Persona("BEST_RATED", 1.02, 6),
            new Persona("CHEAP_SLOW", 0.96, 12),
            new Persona("FAST_PRICEY", 1.08, 3));

    private final CrustdataClient client;
    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final AuditService audit;
    private final ObjectMapper mapper = new ObjectMapper();

    public SupplierDiscovery(CrustdataClient client, SupplierRepository suppliers, ProductRepository products,
                             AuditService audit) {
        this.client = client;
        this.suppliers = suppliers;
        this.products = products;
        this.audit = audit;
    }

    /** Adds verified Crustdata suppliers for this request's item. Returns how many can now quote. */
    public int discover(Long requestId, String category, Map<String, Object> requirements) {
        if (!client.available() || category == null) return 0;
        String phrase = SupplierCheck.searchPhrase(category);
        if (phrase == null) return 0;
        Product reference = referenceProduct(category, requirements);
        if (reference == null) return 0; // nothing meets the spec, so there is nothing to price

        List<Supplier> verified;
        try {
            verified = findCompanies(requestId, category, phrase);
        } catch (RuntimeException e) {
            log.warn("Supplier discovery failed: {}", e.getMessage());
            audit.record(requestId, "SYSTEM", "CRUSTDATA_UNAVAILABLE",
                    "Crustdata unavailable: using the internal supplier catalog",
                    e.getMessage(), Map.of("error", String.valueOf(e.getMessage())));
            return 0;
        }
        if (verified.isEmpty()) return 0;

        long anchor = marketAnchor(requestId, category, requirements, reference);
        for (int i = 0; i < verified.size(); i++) {
            upsertProduct(verified.get(i), reference, anchor, PERSONAS.get(i % PERSONAS.size()));
        }
        return verified.size();
    }

    private List<Supplier> findCompanies(Long requestId, String category, String phrase) {
        ObjectNode body = mapper.createObjectNode();
        body.putObject("search").put("query", phrase).put("mode", "hybrid");
        body.putObject("filters").put("field", "locations.country").put("type", "=").put("value", "IND");
        var fields = body.putArray("fields");
        for (String f : List.of("basic_info.name", "basic_info.primary_domain", "basic_info.description",
                "basic_info.year_founded", "basic_info.professional_network_url", "locations.headquarters",
                "headcount.total")) fields.add(f);
        body.put("limit", MAX_COMPANIES);

        CrustdataClient.Answer answer = client.post("/company/search", body, "company-search-" + category);
        int year = Year.now().getValue();
        List<Supplier> verified = new ArrayList<>();
        List<Map<String, Object>> evidence = new ArrayList<>();
        List<String> lines = new ArrayList<>();

        for (JsonNode c : answer.body().path("companies")) {
            SupplierCheck.Company co = company(c);
            if (co.name() == null || co.name().isBlank()) continue;
            List<String> problems = SupplierCheck.problems(co, category, year);
            boolean ok = problems.isEmpty() && verified.size() < MAX_VERIFIED;
            Supplier s = upsertSupplier(co, problems, verified.size());
            if (ok) verified.add(s);

            Map<String, Object> e = new LinkedHashMap<>();
            e.put("supplierId", s.id);
            e.put("name", co.name());
            e.put("domain", co.domain());
            e.put("linkedinUrl", co.linkedinUrl());
            e.put("yearFounded", co.yearFounded());
            e.put("headcount", co.headcount());
            e.put("headquarters", co.headquarters());
            e.put("verified", problems.isEmpty());
            e.put("problems", problems);
            evidence.add(e);
            lines.add((problems.isEmpty() ? "✓ " : "✗ ") + co.name() + " — "
                    + (problems.isEmpty() ? SupplierCheck.facts(co) : "failed: " + String.join(", ", problems)));
        }

        int passed = (int) evidence.stream().filter(e -> Boolean.TRUE.equals(e.get("verified"))).count();
        String summary = evidence.isEmpty()
                ? "Crustdata found no suppliers for " + category.toLowerCase() + "; using the internal catalog"
                : "Found " + evidence.size() + " real suppliers on Crustdata; " + passed + " passed the vendor check"
                + (verified.size() < passed ? " (top " + verified.size() + " asked to quote)" : "");
        audit.record(requestId, "AGENT", "SUPPLIERS_DISCOVERED", summary,
                String.join("\n", lines) + (lines.isEmpty() ? "" : "\n") + "Check: website and company profile, at least "
                        + SupplierCheck.MIN_YEARS + " years old, at least " + SupplierCheck.MIN_HEADCOUNT
                        + " employees, sells " + category.toLowerCase() + ". " + sourceLine(answer),
                Map.of("source", answer.source(), "fetchedAt", answer.fetchedAt().toString(), "query", phrase,
                        "companies", evidence));
        return verified;
    }

    private long marketAnchor(Long requestId, String category, Map<String, Object> requirements, Product reference) {
        String q = MarketPrice.query(category, requirements);
        try {
            ObjectNode body = mapper.createObjectNode().put("query", q).put("location", "IN");
            body.putArray("sources").add("web");
            CrustdataClient.Answer answer = client.post("/web/search/live", body, "web-search-" + category);
            List<MarketPrice.Result> results = new ArrayList<>();
            for (JsonNode r : answer.body().path("results")) {
                results.add(new MarketPrice.Result(r.path("title").asText(""), r.path("url").asText(""),
                        r.path("snippet").asText("")));
            }
            MarketPrice.Estimate est = MarketPrice.estimate(results, reference.unitPricePaise);
            List<Map<String, Object>> listings = est.used().stream().map(l -> Map.<String, Object>of(
                    "title", l.title(), "url", l.url(), "pricePaise", l.pricePaise())).toList();
            long anchor = est.found() ? est.medianPaise() : reference.unitPricePaise;
            String summary = est.found()
                    ? "Market price " + Money.inr(est.medianPaise()) + " a unit (median of " + est.used().size()
                    + " live listings)"
                    : "No reliable market listings found; quotes anchored to the catalog price "
                    + Money.inr(reference.unitPricePaise);
            String reason = (est.used().isEmpty() ? "" : est.used().stream()
                    .sorted(Comparator.comparingLong(MarketPrice.Listing::pricePaise))
                    .map(l -> Money.inr(l.pricePaise()) + " — " + l.title())
                    .reduce((a, b) -> a + "\n" + b).orElse("") + "\n")
                    + est.dropped() + " used, refurbished or out-of-range listings left out. Catalog price for the same spec: "
                    + Money.inr(reference.unitPricePaise) + ". " + sourceLine(answer);
            audit.record(requestId, "AGENT", "MARKET_PRICE", summary, reason,
                    Map.of("source", answer.source(), "fetchedAt", answer.fetchedAt().toString(), "query", q,
                            "medianPaise", est.medianPaise(), "catalogPaise", reference.unitPricePaise,
                            "dropped", est.dropped(), "listings", listings));
            return anchor;
        } catch (RuntimeException e) {
            log.warn("Market price lookup failed: {}", e.getMessage());
            audit.record(requestId, "SYSTEM", "CRUSTDATA_UNAVAILABLE",
                    "Market price unavailable: quotes anchored to the catalog price " + Money.inr(reference.unitPricePaise),
                    e.getMessage(), Map.of("error", String.valueOf(e.getMessage())));
            return reference.unitPricePaise;
        }
    }

    private Supplier upsertSupplier(SupplierCheck.Company co, List<String> problems, int verifiedIndex) {
        Supplier s = suppliers.findFirstByCrustdataCompanyId(co.crustdataId()).orElseGet(Supplier::new);
        boolean ok = problems.isEmpty();
        if (s.id == null) {
            Persona p = PERSONAS.get(verifiedIndex % PERSONAS.size());
            s.personality = p.personality();
            s.avgLeadDays = p.leadDays();
            s.rating = new BigDecimal("4.0"); // no public rating data: neutral, the same for every discovered vendor
            s.paymentTerms = "Net 30";
        }
        s.name = co.name().length() > 120 ? co.name().substring(0, 120) : co.name();
        s.source = "CRUSTDATA";
        s.crustdataCompanyId = co.crustdataId();
        s.domain = co.domain();
        s.linkedinUrl = co.linkedinUrl();
        s.yearFounded = co.yearFounded();
        s.headcount = co.headcount();
        s.headquarters = co.headquarters();
        s.description = co.description();
        s.approved = ok;
        s.kycDone = ok;
        String note = ok ? "Verified on Crustdata: " + SupplierCheck.facts(co)
                : "Failed the Crustdata check: " + String.join(", ", problems);
        s.verificationNote = note.length() > 255 ? note.substring(0, 254) + "…" : note;
        s.verifiedAt = Instant.now();
        return suppliers.save(s);
    }

    private void upsertProduct(Supplier s, Product ref, long anchorPaise, Persona persona) {
        String sku = "CD" + s.crustdataCompanyId + "-" + ref.sku;
        if (sku.length() > 60) sku = sku.substring(0, 60);
        Product p = products.findFirstBySupplierIdAndSku(s.id, sku).orElseGet(Product::new);
        Map<String, Object> specs = new LinkedHashMap<>(Json.readMap(ref.specs));
        specs.put("price_basis", "Simulated quote: market price × " + persona.factor());
        specs.put("market_price_paise", anchorPaise);
        p.supplierId = s.id;
        p.sku = sku;
        p.name = ref.name;
        p.category = ref.category;
        p.specs = Json.write(specs);
        p.unitPricePaise = Math.round(anchorPaise * persona.factor());
        p.stock = 100;
        products.save(p);
    }

    /** The cheapest catalog product that meets the spec: the item the discovered suppliers quote on. */
    private Product referenceProduct(String category, Map<String, Object> requirements) {
        List<Supplier> catalogVendors = suppliers.findBySource("CATALOG");
        var ids = catalogVendors.stream().map(v -> v.id).toList();
        return products.findByCategory(category).stream()
                .filter(p -> ids.contains(p.supplierId))
                .filter(p -> CatalogService.matches(p, requirements))
                .min(Comparator.comparingLong(p -> p.unitPricePaise))
                .orElse(null);
    }

    private static SupplierCheck.Company company(JsonNode c) {
        JsonNode b = c.path("basic_info");
        return new SupplierCheck.Company(
                c.path("crustdata_company_id").asLong(),
                text(b, "name"), text(b, "primary_domain"), text(b, "professional_network_url"),
                b.hasNonNull("year_founded") ? b.get("year_founded").asInt() : null,
                c.path("headcount").hasNonNull("total") ? c.path("headcount").get("total").asInt() : null,
                text(c.path("locations"), "headquarters"), text(b, "description"));
    }

    private static String text(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asText() : null;
    }

    private static String sourceLine(CrustdataClient.Answer a) {
        return switch (a.source()) {
            case "LIVE" -> "Source: Crustdata, fetched " + HHMM.format(a.fetchedAt()) + ".";
            case "CACHE" -> "Source: Crustdata, fetched " + HHMM.format(a.fetchedAt()) + " (cached).";
            default -> "Source: Crustdata snapshot from " + HHMM.format(a.fetchedAt()) + " (offline mode).";
        };
    }
}
