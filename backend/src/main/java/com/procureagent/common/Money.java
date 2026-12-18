package com.procureagent.common;

/** Money is always held as long paise. This class only formats it for humans, in Indian digit grouping. */
public final class Money {
    private Money() {}

    /** Formats paise as rupees with lakh grouping, for example 1500000000 becomes "Rs 1,50,00,000". */
    public static String inr(long paise) {
        long rupees = Math.round(paise / 100.0);
        boolean negative = rupees < 0;
        String digits = Long.toString(Math.abs(rupees));
        StringBuilder out = new StringBuilder();
        int len = digits.length();
        if (len <= 3) {
            out.append(digits);
        } else {
            String head = digits.substring(0, len - 3);
            String tail = digits.substring(len - 3);
            StringBuilder grouped = new StringBuilder();
            for (int i = head.length(); i > 0; i -= 2) {
                grouped.insert(0, head.substring(Math.max(0, i - 2), i));
                if (i - 2 > 0) grouped.insert(0, ',');
            }
            out.append(grouped).append(',').append(tail);
        }
        return (negative ? "-Rs " : "Rs ") + out;
    }

    public static long rupees(long rupees) {
        return rupees * 100;
    }
}
