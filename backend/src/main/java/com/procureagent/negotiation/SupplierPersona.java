package com.procureagent.negotiation;

/**
 * How much each kind of supplier will move on price. The limits are enforced in Java;
 * Claude only writes the words of the reply.
 */
public enum SupplierPersona {
    CHEAP_SLOW(0.03, "a price-focused wholesaler with thin margins who rarely discounts"),
    FAST_PRICEY(0.08, "a premium fast-delivery vendor with room to discount for good customers"),
    BEST_RATED(0.05, "a reputable enterprise supplier who values long-term relationships"),
    NEW_VENDOR(0.12, "a new, pushy vendor eager to close fast and insisting on advance payment");

    /** Largest discount off the quoted price the supplier will accept. */
    public final double maxDiscount;
    public final String description;

    /** Extra discount any supplier gives for paying upfront by card. */
    public static final double UPFRONT_BONUS = 0.02;
    public static final int MAX_ROUNDS = 3;

    SupplierPersona(double maxDiscount, String description) {
        this.maxDiscount = maxDiscount;
        this.description = description;
    }

    public static SupplierPersona of(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            return BEST_RATED;
        }
    }

    public long floor(long startPaise) {
        return Math.round(startPaise * (1 - maxDiscount));
    }

    public long floorWithUpfront(long startPaise) {
        return Math.round(startPaise * (1 - maxDiscount - UPFRONT_BONUS));
    }
}
