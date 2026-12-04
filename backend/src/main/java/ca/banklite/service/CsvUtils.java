package ca.banklite.service;

/** CSV escaping, including protection against "CSV/formula injection". */
public final class CsvUtils {

    private CsvUtils() {
    }

    /**
     * Escapes a free-text cell. A description like {@code =HYPERLINK("http://evil")} would be
     * executed as a formula when the customer opens the export in Excel, so text starting with
     * = + - @ (or tab / carriage return) is prefixed with an apostrophe (OWASP recommendation).
     */
    public static String textCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String safe = value;
        char first = safe.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            safe = "'" + safe;
        }
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            safe = "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
