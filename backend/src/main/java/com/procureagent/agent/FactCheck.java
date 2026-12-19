package com.procureagent.agent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the money in what the LLM writes against the numbers its tools actually returned in this run.
 * An amount no tool produced (a made-up price or a wrong total) is withheld before anyone sees it, and the
 * decision log says so. Pure Java, so the check itself cannot hallucinate.
 */
public final class FactCheck {
    private static final Pattern AMOUNT = Pattern.compile(
            "(?:₹|Rs\\.?|INR)\\s?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s?(lakh|lac|crore|cr|L|K|k)?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("[0-9][0-9,]*(?:\\.[0-9]+)?");

    /** Rupee amounts the agent may cite, and unit counts (to allow per-unit figures). */
    private final Set<Long> rupees = new HashSet<>();
    private final Set<Integer> quantities = new HashSet<>();

    /** The text with unsupported amounts withheld, and the amounts that were. */
    public record Result(String text, List<String> unsupported) {
        public boolean clean() {
            return unsupported.isEmpty();
        }
    }

    /** Learns every number in free text, e.g. the state summary the agent starts from. */
    public void learnText(String text) {
        if (text == null) return;
        Matcher m = AMOUNT.matcher(text);
        while (m.find()) rupees.add(rupees(m.group(1), m.group(2)));
        Matcher n = NUMBER.matcher(text);
        while (n.find()) {
            Long v = parse(n.group());
            if (v != null) rupees.add(v);
        }
    }

    /** Learns every number in a tool result. Values under keys ending in "paise" are converted to rupees. */
    public void learn(Object value) {
        learn(null, value);
    }

    private void learn(String key, Object value) {
        if (value instanceof Map<?, ?> map) {
            map.forEach((k, v) -> learn(String.valueOf(k), v));
        } else if (value instanceof Iterable<?> list) {
            for (Object v : list) learn(key, v);
        } else if (value instanceof Number n) {
            long raw = Math.round(n.doubleValue());
            String k = key == null ? "" : key.toLowerCase();
            if (k.endsWith("paise")) rupees.add(Math.round(n.doubleValue() / 100));
            else rupees.add(raw);
            if ((k.equals("qty") || k.equals("quantity")) && raw > 1 && raw < 100_000) quantities.add((int) raw);
        } else if (value instanceof String s) {
            learnText(s);
        }
    }

    public Result check(String text) {
        if (text == null || text.isBlank()) return new Result(text, List.of());
        List<String> unsupported = new ArrayList<>();
        StringBuilder out = new StringBuilder();
        Matcher m = AMOUNT.matcher(text);
        while (m.find()) {
            long amount = rupees(m.group(1), m.group(2));
            if (amount < 100 || supported(amount)) continue; // tiny numbers are not prices
            unsupported.add(m.group().trim());
            m.appendReplacement(out, Matcher.quoteReplacement("[amount withheld: not backed by data]"));
        }
        m.appendTail(out);
        return new Result(unsupported.isEmpty() ? text : out.toString(), unsupported);
    }

    private boolean supported(long amount) {
        for (long k : rupees) {
            if (close(amount, k)) return true;
            for (int q : quantities) {
                if (close(amount * q, k) || close(amount, k * q)) return true;
            }
        }
        return false;
    }

    /** Equal within rounding: ₹6.47L for ₹6,47,700 is fine, ₹5,00,000 for it is not. */
    private static boolean close(long a, long b) {
        return Math.abs(a - b) <= Math.max(1, Math.round(b * 0.005));
    }

    private static long rupees(String digits, String unit) {
        Long base = parse(digits);
        double v = base == null ? 0 : Double.parseDouble(digits.replace(",", ""));
        if (unit == null) return Math.round(v);
        return switch (unit.toLowerCase()) {
            case "lakh", "lac", "l" -> Math.round(v * 100_000);
            case "crore", "cr" -> Math.round(v * 10_000_000);
            case "k" -> Math.round(v * 1_000);
            default -> Math.round(v);
        };
    }

    private static Long parse(String digits) {
        try {
            return Math.round(Double.parseDouble(digits.replace(",", "")));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
