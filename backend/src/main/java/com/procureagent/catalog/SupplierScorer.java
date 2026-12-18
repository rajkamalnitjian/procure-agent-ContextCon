package com.procureagent.catalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic supplier scoring with fixed weights, so the winner can always be explained.
 * Price 40%, delivery 25%, rating 20%, policy fit 15%.
 */
public final class SupplierScorer {
    public static final double W_PRICE = 0.40;
    public static final double W_DELIVERY = 0.25;
    public static final double W_RATING = 0.20;
    public static final double W_POLICY = 0.15;

    private SupplierScorer() {}

    /** One candidate offer to score. daysAvailable is null when the requester gave no deadline. */
    public record Candidate(String key, String supplierName, long totalPaise, int leadDays, double rating,
                            boolean approvedVendor, boolean fullAdvance, Integer daysAvailable) {}

    public record Scored(Candidate candidate, double score, Map<String, Double> breakdown, boolean missesDeadline) {}

    public static List<Scored> score(List<Candidate> candidates) {
        if (candidates.isEmpty()) return List.of();
        long minTotal = candidates.stream().mapToLong(Candidate::totalPaise).min().orElseThrow();
        int minLead = candidates.stream().mapToInt(Candidate::leadDays).min().orElseThrow();

        List<Scored> out = new ArrayList<>();
        for (Candidate c : candidates) {
            boolean misses = c.daysAvailable() != null && c.leadDays() > c.daysAvailable();
            double price = 100.0 * minTotal / c.totalPaise();
            double delivery = misses ? 0 : 100.0 * Math.max(minLead, 1) / Math.max(c.leadDays(), 1);
            double rating = 100.0 * c.rating() / 5.0;
            double policy = (c.approvedVendor() && !c.fullAdvance()) ? 100 : 0;
            double total = W_PRICE * price + W_DELIVERY * delivery + W_RATING * rating + W_POLICY * policy;

            Map<String, Double> breakdown = new LinkedHashMap<>();
            breakdown.put("price", round(price));
            breakdown.put("delivery", round(delivery));
            breakdown.put("rating", round(rating));
            breakdown.put("policyFit", round(policy));
            out.add(new Scored(c, round(total), breakdown, misses));
        }
        out.sort(Comparator.comparingDouble(Scored::score).reversed());
        return out;
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
