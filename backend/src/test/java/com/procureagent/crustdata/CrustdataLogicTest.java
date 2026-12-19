package com.procureagent.crustdata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrustdataLogicTest {

    @Test
    void marketPriceDropsUsedListingsAndOutliersAndTakesMedian() {
        List<MarketPrice.Result> results = List.of(
                new MarketPrice.Result("Dell Core 5 16GB 512GB", "https://a", "Buy at best price of ₹ 55000 by Hariom"),
                new MarketPrice.Result("HP 15 Core 5 16GB", "https://b", "Price Rs. 62,490 with GST"),
                new MarketPrice.Result("Refurbished Dell i5 16GB", "https://c", "Only ₹ 21,000"),
                new MarketPrice.Result("Lenovo i5 for sale", "https://www.olx.in/x", "₹ 16,000"),
                new MarketPrice.Result("Laptop bag", "https://d", "₹ 999"),
                new MarketPrice.Result("Lenovo ThinkPad i5 16GB", "https://e", "MRP 1,35,000. ₹77,990 premium build"));
        MarketPrice.Estimate e = MarketPrice.estimate(results, 56_437_00);
        assertEquals(3, e.used().size());
        assertEquals(3, e.dropped());
        assertEquals(62_490_00, e.medianPaise());
    }

    @Test
    void marketPriceFromRealSnapshotIsSane() throws Exception {
        JsonNode snap = read("web-search-LAPTOP");
        List<MarketPrice.Result> results = new ArrayList<>();
        for (JsonNode r : snap.path("results")) {
            results.add(new MarketPrice.Result(r.path("title").asText(), r.path("url").asText(), r.path("snippet").asText()));
        }
        MarketPrice.Estimate e = MarketPrice.estimate(results, 49_302_00);
        if (e.found()) {
            assertTrue(e.medianPaise() >= 49_302_00 * 0.5 && e.medianPaise() <= 49_302_00 * 2);
        }
    }

    @Test
    void supplierCheckGivesReasons() {
        var tiny = new SupplierCheck.Company(1, "J.K INFOSYSTEM", "jkinfosystem.com", "https://linkedin.com/company/jk",
                1999, 2, "Chennai, Tamil Nadu, India", "Distributor of laptops and desktops");
        assertEquals(List.of("2 employees"), SupplierCheck.problems(tiny, "LAPTOP", 2026));

        var fresh = new SupplierCheck.Company(2, "Gaj", null, null, 2026, null, null, "Office furniture");
        var p = SupplierCheck.problems(fresh, "LAPTOP", 2026);
        assertTrue(p.contains("no website"));
        assertTrue(p.contains("founded 2026"));
        assertTrue(p.contains("headcount unknown"));
        assertTrue(p.contains("does not say it sells laptop"));

        var good = new SupplierCheck.Company(3, "Mehta Infotech", "mehta-group.in", "https://linkedin.com/company/mehta",
                2001, 9, "Mumbai, Maharashtra, India", "IT hardware distributor of business laptops");
        assertTrue(SupplierCheck.problems(good, "LAPTOP", 2026).isEmpty());
        assertEquals("founded 2001 · 9 employees · Mumbai · mehta-group.in", SupplierCheck.facts(good));
    }

    @Test
    void laptopSnapshotHasVerifiedAndRejectedCompanies() throws Exception {
        int passed = 0, failed = 0;
        for (JsonNode c : read("company-search-LAPTOP").path("companies")) {
            JsonNode b = c.path("basic_info");
            var co = new SupplierCheck.Company(c.path("crustdata_company_id").asLong(), b.path("name").asText(),
                    b.path("primary_domain").asText(null), b.path("professional_network_url").asText(null),
                    b.hasNonNull("year_founded") ? b.get("year_founded").asInt() : null,
                    c.path("headcount").hasNonNull("total") ? c.path("headcount").get("total").asInt() : null,
                    c.path("locations").path("headquarters").asText(null), b.path("description").asText(""));
            if (SupplierCheck.problems(co, "LAPTOP", 2026).isEmpty()) passed++; else failed++;
        }
        assertTrue(passed >= 1, "at least one real laptop supplier should pass");
        assertTrue(failed >= 1, "the demo should show a rejected supplier");
    }

    @Test
    void queryIncludesSpecs() {
        String q = MarketPrice.query("LAPTOP", Map.of("ram_gb", 16));
        assertEquals("business laptop 16GB RAM price India", q);
        assertFalse(MarketPrice.query("SERVER", Map.of()).isBlank());
    }

    private static JsonNode read(String name) throws Exception {
        try (InputStream in = CrustdataLogicTest.class.getResourceAsStream("/crustdata-snapshots/" + name + ".json")) {
            return new ObjectMapper().readTree(in);
        }
    }
}
