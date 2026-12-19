package com.procureagent.agent;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A rule-based request parser used when no Claude API key is set, so the whole flow
 * can run offline and in tests. Claude does a better job; this is the safety net.
 */
public final class ScriptedParser {
    private ScriptedParser() {}

    private static final Map<String, String> CATEGORY_WORDS = new LinkedHashMap<>();

    static {
        CATEGORY_WORDS.put("laptop", "LAPTOP");
        CATEGORY_WORDS.put("notebook", "LAPTOP");
        CATEGORY_WORDS.put("monitor", "MONITOR");
        CATEGORY_WORDS.put("screen", "MONITOR");
        CATEGORY_WORDS.put("chair", "FURNITURE");
        CATEGORY_WORDS.put("desk", "FURNITURE");
        CATEGORY_WORDS.put("server", "SERVER");
        CATEGORY_WORDS.put("gpu", "SERVER");
        CATEGORY_WORDS.put("nas", "SERVER");
        CATEGORY_WORDS.put("switch", "NETWORK");
        CATEGORY_WORDS.put("router", "NETWORK");
        CATEGORY_WORDS.put("access point", "NETWORK");
        CATEGORY_WORDS.put("firewall", "NETWORK");
        CATEGORY_WORDS.put("keyboard", "PERIPHERAL");
        CATEGORY_WORDS.put("mouse", "PERIPHERAL");
        CATEGORY_WORDS.put("headset", "PERIPHERAL");
        CATEGORY_WORDS.put("webcam", "PERIPHERAL");
        CATEGORY_WORDS.put("dock", "PERIPHERAL");
        CATEGORY_WORDS.put("cloud", "CLOUD");
        CATEGORY_WORDS.put("license", "SOFTWARE");
        CATEGORY_WORDS.put("licence", "SOFTWARE");
        CATEGORY_WORDS.put("software", "SOFTWARE");
    }

    private static final Pattern QTY = Pattern.compile(
            "\\b(\\d{1,4})\\s*(?:x\\s*)?(?:new\\s+)?(?:units?\\s+of\\s+)?[a-z]*\\s*(laptops?|notebooks?|monitors?|screens?|chairs?|desks?|servers?|switch(?:es)?|keyboards?|headsets?|webcams?|docks?|licen[cs]es?|seats?|units?|pcs)",
            Pattern.CASE_INSENSITIVE);
    /** A count without an item word next to it: "5 of the usual things", "10 units", "3 nos". */
    private static final Pattern LOOSE_QTY = Pattern.compile(
            "\\b(\\d{1,4})\\s+(?:of\\b|x\\b|units?\\b|pcs\\b|nos\\b|items?\\b|things?\\b|pieces?\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET = Pattern.compile(
            "(?:₹|\\brs\\.?|\\binr)\\s*(\\d[\\d.,]*)\\s*(l|lakh|lakhs|lac|k|cr|crore)?\\b|\\b(\\d[\\d.]*)\\s*(l|lakh|lakhs|lac|cr|crore)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RAM = Pattern.compile("(\\d{1,3})\\s*gb\\s*(?:of\\s*)?ram", Pattern.CASE_INSENSITIVE);
    private static final Pattern STORAGE = Pattern.compile("(\\d{1,4})\\s*(gb|tb)\\s*(?:ssd|storage)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GPUS = Pattern.compile("(\\d{1,2})\\s*(?:x\\s*)?-?\\s*gpus?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ISO_DATE = Pattern.compile("\\b(20\\d\\d-\\d\\d-\\d\\d)\\b");
    private static final Pattern MONTH_DAY = Pattern.compile(
            "\\bby\\s+(?:the\\s+)?(?:(\\d{1,2})(?:st|nd|rd|th)?\\s+)?([a-z]{3,9})\\.?(?:\\s+(\\d{1,2})(?:st|nd|rd|th)?)?",
            Pattern.CASE_INSENSITIVE);

    public static Map<String, Object> parse(String text, LocalDate today) {
        String lower = text.toLowerCase(Locale.ROOT);
        Map<String, Object> out = new LinkedHashMap<>();

        String category = null;
        for (var e : CATEGORY_WORDS.entrySet()) {
            if (lower.contains(e.getKey())) {
                category = e.getValue();
                break;
            }
        }
        out.put("category", category);

        Matcher q = QTY.matcher(text);
        Matcher loose = LOOSE_QTY.matcher(text);
        out.put("qty", q.find() ? Integer.parseInt(q.group(1)) : loose.find() ? Integer.parseInt(loose.group(1)) : 1);

        Map<String, Object> req = new LinkedHashMap<>();
        // Furniture covers both chairs and desks: say which, or the cheapest desk wins a chair request.
        if (lower.contains("chair")) req.put("item", "chair");
        else if (lower.contains("desk")) req.put("item", "desk");
        Matcher ram = RAM.matcher(text);
        if (ram.find()) req.put("ram_gb", Integer.parseInt(ram.group(1)));
        Matcher st = STORAGE.matcher(text);
        if (st.find()) {
            int v = Integer.parseInt(st.group(1));
            req.put("storage_gb", st.group(2).equalsIgnoreCase("tb") ? v * 1024 : v);
        }
        Matcher gpu = GPUS.matcher(text);
        if (gpu.find()) req.put("gpus", Integer.parseInt(gpu.group(1)));
        else if (lower.contains("gpu")) req.put("gpus", 1);
        out.put("requirements", req);

        Matcher b = BUDGET.matcher(text);
        if (b.find()) out.put("budget_inr", rupees(b.group(1) != null ? b.group(1) : b.group(3),
                b.group(2) != null ? b.group(2) : b.group(4)));

        LocalDate date = date(text, today);
        if (date != null) out.put("needed_by", date.toString());

        out.put("missing_fields", category == null ? java.util.List.of("category") : java.util.List.of());
        out.put("summary", out.get("qty") + " x " + (category == null ? "unknown item" : category.toLowerCase()));
        return out;
    }

    static long rupees(String number, String unit) {
        double n = Double.parseDouble(number.replace(",", ""));
        if (unit == null) return Math.round(n);
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "k" -> Math.round(n * 1_000);
            case "l", "lakh", "lakhs", "lac" -> Math.round(n * 100_000);
            case "cr", "crore" -> Math.round(n * 10_000_000);
            default -> Math.round(n);
        };
    }

    static LocalDate date(String text, LocalDate today) {
        Matcher iso = ISO_DATE.matcher(text);
        if (iso.find()) return LocalDate.parse(iso.group(1));
        Matcher m = MONTH_DAY.matcher(text);
        while (m.find()) {
            Month month = month(m.group(2));
            String day = m.group(1) != null ? m.group(1) : m.group(3);
            if (month == null) {
                if (m.group(2).equalsIgnoreCase("next") && text.toLowerCase().contains("next month")) {
                    return today.plusMonths(1).withDayOfMonth(1);
                }
                continue;
            }
            int d = day == null ? 1 : Integer.parseInt(day);
            LocalDate candidate = LocalDate.of(today.getYear(), month, Math.min(d, month.length(false)));
            return candidate.isBefore(today) ? candidate.plusYears(1) : candidate;
        }
        return null;
    }

    private static Month month(String word) {
        for (Month mo : Month.values()) {
            String full = mo.getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase();
            if (word.length() >= 3 && full.startsWith(word.toLowerCase())) return mo;
        }
        return null;
    }
}
