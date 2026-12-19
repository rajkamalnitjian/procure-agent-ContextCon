package com.procureagent.mail;

import org.springframework.web.util.HtmlUtils;

import java.util.List;

/** Small HTML helpers for supplier emails. All text from users, suppliers or the LLM goes through esc(). */
public final class MailTemplates {
    private MailTemplates() {}

    public static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }

    /** Escapes text and keeps its line breaks. */
    public static String para(String s) {
        return "<p>" + esc(s).replace("\n", "<br>") + "</p>";
    }

    /** A two-column table of label and value pairs. Values are escaped. */
    public static String facts(List<String[]> rows) {
        StringBuilder b = new StringBuilder("<table style=\"border-collapse:collapse;margin:12px 0\">");
        for (String[] r : rows) {
            b.append("<tr><td style=\"padding:4px 16px 4px 0;color:#666\">").append(esc(r[0]))
                    .append("</td><td style=\"padding:4px 0\"><b>").append(esc(r[1])).append("</b></td></tr>");
        }
        return b.append("</table>").toString();
    }

    /** A table with a header row. Cells are escaped. */
    public static String table(List<String> header, List<List<String>> rows) {
        StringBuilder b = new StringBuilder(
                "<table style=\"border-collapse:collapse;margin:12px 0;width:100%\"><tr>");
        for (String h : header) {
            b.append("<th style=\"text-align:left;border-bottom:2px solid #333;padding:6px\">")
                    .append(esc(h)).append("</th>");
        }
        b.append("</tr>");
        for (List<String> row : rows) {
            b.append("<tr>");
            for (String c : row) {
                b.append("<td style=\"border-bottom:1px solid #ddd;padding:6px\">").append(esc(c)).append("</td>");
            }
            b.append("</tr>");
        }
        return b.append("</table>").toString();
    }

    static String wrap(String title, String body) {
        return "<!DOCTYPE html><html><body style=\"font-family:Arial,sans-serif;font-size:14px;color:#222;"
                + "max-width:680px\"><h2 style=\"margin:0 0 12px\">" + esc(title) + "</h2>" + body
                + "<hr style=\"margin-top:24px;border:none;border-top:1px solid #ddd\">"
                + "<p style=\"color:#888;font-size:12px\">Sent by ProcureAgent (hackathon demo). "
                + "Supplier replies are simulated.</p></body></html>";
    }
}
