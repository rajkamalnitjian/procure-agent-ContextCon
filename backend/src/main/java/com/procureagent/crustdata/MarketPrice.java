package com.procureagent.crustdata;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns web search results into a market price: pulls ₹ amounts out of listing snippets, drops used,
 * refurbished and second-hand listings and amounts far from the expected price, and takes the median.
 * Pure functions, so every number can be traced to a listing.
 */
public final class MarketPrice {
    private MarketPrice() {}

    /** One search result. */
    public record Result(String title, String url, String snippet) {}

    /** A listing that gave a price. */
    public record Listing(String title, String url, long pricePaise) {}

    /** The market price and the listings it came from. medianPaise is 0 when no listing survived. */
    public record Estimate(long medianPaise, List<Listing> used, int dropped) {
        public boolean found() {
            return medianPaise > 0;
        }
    }

    private static final Pattern PRICE = Pattern.compile("(?:₹|Rs\\.?|INR)\\s?([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT_NEW = Pattern.compile(
            "refurb|renewed|pre-?owned|second[ -]?hand|\\bused\\b|for sale|olx|quikr|cashify|\\brent(al)?\\b|\\bemi\\b|/month|per month",
            Pattern.CASE_INSENSITIVE);

    /**
     * expectedPaise is the catalog price for the same spec; prices outside 0.5x to 2x of it are dropped
     * (accessories, bundles, typos). Pass 0 to keep every price.
     */
    public static Estimate estimate(List<Result> results, long expectedPaise) {
        List<Listing> kept = new ArrayList<>();
        int dropped = 0;
        for (Result r : results) {
            String text = (nz(r.title()) + " " + nz(r.snippet()));
            if (NOT_NEW.matcher(text + " " + nz(r.url())).find()) {
                dropped++;
                continue;
            }
            Long price = firstPrice(text);
            if (price == null) continue;
            long paise = price * 100;
            if (expectedPaise > 0 && (paise < expectedPaise * 0.5 || paise > expectedPaise * 2)) {
                dropped++;
                continue;
            }
            kept.add(new Listing(shorten(r.title()), r.url(), paise));
        }
        if (kept.isEmpty()) return new Estimate(0, List.of(), dropped);
        List<Listing> sorted = new ArrayList<>(kept);
        sorted.sort(Comparator.comparingLong(Listing::pricePaise));
        int n = sorted.size();
        long median = n % 2 == 1 ? sorted.get(n / 2).pricePaise()
                : (sorted.get(n / 2 - 1).pricePaise() + sorted.get(n / 2).pricePaise()) / 2;
        return new Estimate(median, kept, dropped);
    }

    /** The first rupee amount in the text, in whole rupees. */
    static Long firstPrice(String text) {
        Matcher m = PRICE.matcher(text);
        while (m.find()) {
            String digits = m.group(1).replace(",", "");
            try {
                double v = Double.parseDouble(digits);
                if (v >= 100) return Math.round(v);
            } catch (NumberFormatException ignored) {
                // try the next match
            }
        }
        return null;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String shorten(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > 90 ? t.substring(0, 89) + "…" : t;
    }

    /** The search phrase for a category and its required specs, e.g. "business laptop i5 16GB RAM price India". */
    public static String query(String category, java.util.Map<String, Object> requirements) {
        StringBuilder q = new StringBuilder(switch (category.toUpperCase(Locale.ROOT)) {
            case "LAPTOP" -> "business laptop";
            case "MONITOR" -> "office monitor";
            case "FURNITURE" -> requirements != null && "desk".equals(requirements.get("item")) ? "office desk"
                    : "office ergonomic chair";
            case "SERVER" -> "rack server";
            case "NETWORK" -> "network switch";
            case "PERIPHERAL" -> "keyboard mouse";
            default -> category.toLowerCase(Locale.ROOT);
        });
        if (requirements != null) {
            requirements.forEach((k, v) -> {
                String key = k.toLowerCase(Locale.ROOT);
                if (key.equals("ram_gb")) q.append(' ').append(v).append("GB RAM");
                else if (key.equals("storage_gb")) q.append(' ').append(v).append("GB SSD");
                else if (key.equals("screen_in")) q.append(' ').append(v).append(" inch");
                else if (key.equals("cpu") || key.equals("type") || key.equals("ports")) q.append(' ').append(v);
            });
        }
        return q.append(" price India").toString();
    }
}
