package com.procureagent.crustdata;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Decides whether a company found on Crustdata is safe to buy from. Pure Java, no LLM: the facts come
 * from Crustdata and the thresholds are fixed, so every pass or fail can be explained.
 */
public final class SupplierCheck {
    public static final int MIN_YEARS = 2;
    public static final int MIN_HEADCOUNT = 5;

    private SupplierCheck() {}

    /** The company facts the check uses, as Crustdata returned them. */
    public record Company(long crustdataId, String name, String domain, String linkedinUrl, Integer yearFounded,
                          Integer headcount, String headquarters, String description) {}

    /** Words a supplier's description must contain to show it sells the category. */
    static final Map<String, List<String>> CATEGORY_WORDS = Map.of(
            "LAPTOP", List.of("laptop", "notebook", "computer"),
            "MONITOR", List.of("monitor", "display"),
            "PERIPHERAL", List.of("peripheral", "keyboard", "mouse", "accessor"),
            "NETWORK", List.of("network", "router", "switch"),
            "SERVER", List.of("server", "workstation", "data center", "datacenter"),
            "FURNITURE", List.of("furniture", "chair", "desk", "seating"));

    /** The company search phrase for a category. */
    public static String searchPhrase(String category) {
        return switch (category.toUpperCase(Locale.ROOT)) {
            case "LAPTOP" -> "IT hardware distributor business laptops computers for companies";
            case "MONITOR" -> "IT hardware distributor monitors displays for offices";
            case "PERIPHERAL" -> "computer peripherals keyboards mice accessories distributor";
            case "NETWORK" -> "networking equipment switches routers distributor";
            case "SERVER" -> "enterprise servers workstations data center hardware supplier";
            case "FURNITURE" -> "office furniture ergonomic chairs desks manufacturer supplier";
            default -> null;
        };
    }

    /** Why the company fails the check; empty when it passes. */
    public static List<String> problems(Company c, String category, int currentYear) {
        List<String> out = new ArrayList<>();
        if (blank(c.domain())) out.add("no website");
        if (blank(c.linkedinUrl())) out.add("no company profile");
        if (c.yearFounded() == null) out.add("founding year unknown");
        else if (currentYear - c.yearFounded() < MIN_YEARS) out.add("founded " + c.yearFounded());
        if (c.headcount() == null) out.add("headcount unknown");
        else if (c.headcount() < MIN_HEADCOUNT) out.add(c.headcount() + (c.headcount() == 1 ? " employee" : " employees"));
        List<String> words = CATEGORY_WORDS.get(category.toUpperCase(Locale.ROOT));
        String d = c.description() == null ? "" : c.description().toLowerCase(Locale.ROOT);
        if (words != null && words.stream().noneMatch(d::contains)) {
            out.add("does not say it sells " + category.toLowerCase(Locale.ROOT));
        }
        return out;
    }

    /** One line of facts for the decision log, e.g. "founded 1993 · 120 employees · Chennai". */
    public static String facts(Company c) {
        List<String> parts = new ArrayList<>();
        if (c.yearFounded() != null) parts.add("founded " + c.yearFounded());
        if (c.headcount() != null) parts.add(c.headcount() + " employees");
        if (!blank(c.headquarters())) parts.add(c.headquarters().split(",")[0].trim());
        if (!blank(c.domain())) parts.add(c.domain());
        return String.join(" · ", parts);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
