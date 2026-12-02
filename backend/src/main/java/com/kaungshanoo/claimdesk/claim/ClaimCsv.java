package com.kaungshanoo.claimdesk.claim;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Writes claims as CSV (RFC 4180) that opens cleanly in Excel, Google Sheets and Numbers: a UTF-8 byte order mark
 * so Excel reads names in any language, CRLF line endings, and every field quoted when it holds a comma, quote or
 * line break. Amounts are plain numbers and times are UTC in a form spreadsheets read as dates, so they sort and
 * sum.
 *
 * <p>Customers write the descriptions and names, so a cell can't be allowed to start a formula: Excel runs
 * {@code =HYPERLINK(...)} and the like when the file is opened (CSV injection). Text starting with {@code = + - @},
 * even after leading spaces (some importers trim them), or with a tab or carriage return gets a leading {@code '},
 * which spreadsheets show as plain text.
 */
final class ClaimCsv {

    /** One exported claim with its decision, if it has one. */
    record Row(Claim claim, ClaimEvent decision) {}

    /**
     * The claims to write, and how many matched in all: more than {@code rows} when the export was cut off at its
     * limit.
     */
    record Export(List<Row> rows, long totalMatching) {}

    static final String BYTE_ORDER_MARK = "\uFEFF";

    static final List<String> HEADER = List.of(
            "Reference",
            "Status",
            "Type",
            "Incident date",
            "Amount claimed",
            "Customer name",
            "Customer email",
            "Description",
            "Reviewer",
            "Submitted at (UTC)",
            "Decided at (UTC)",
            "Decision note");

    private static final DateTimeFormatter UTC_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private ClaimCsv() {}

    static void write(List<Row> rows, Writer out) throws IOException {
        out.write(BYTE_ORDER_MARK);
        writeLine(HEADER, out);
        for (Row row : rows) {
            writeLine(fields(row), out);
        }
        out.flush();
    }

    private static List<String> fields(Row row) {
        Claim claim = row.claim();
        ClaimEvent decision = row.decision();
        var reviewer = claim.getReviewer();
        return List.of(
                claim.getReference(),
                label(claim.getStatus()),
                label(claim.getType()),
                date(claim.getIncidentDate()),
                amount(claim.getAmountClaimed()),
                claim.getCustomer().getFullName(),
                claim.getCustomer().getEmail(),
                claim.getDescription(),
                reviewer == null ? "" : reviewer.getFullName(),
                time(claim.getCreatedAt()),
                decision == null ? "" : time(decision.getCreatedAt()),
                decision == null || decision.getNote() == null ? "" : decision.getNote());
    }

    private static void writeLine(List<String> fields, Writer out) throws IOException {
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                out.write(',');
            }
            out.write(cell(fields.get(i)));
        }
        out.write("\r\n");
    }

    /** One field, made safe to open in a spreadsheet and quoted if it needs to be. */
    static String cell(String value) {
        String text = neutralizeFormula(value);
        boolean needsQuotes = text.indexOf(',') >= 0
                || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0;
        return needsQuotes ? '"' + text.replace("\"", "\"\"") + '"' : text;
    }

    private static String neutralizeFormula(String value) {
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        String trimmed = value.stripLeading();
        boolean formula = first == '\t'
                || first == '\r'
                || (!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0);
        return formula ? "'" + value : value;
    }

    // "In review", as the app shows it
    private static String label(Enum<?> value) {
        String words = value.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private static String date(LocalDate date) {
        return date.toString();
    }

    private static String amount(BigDecimal amount) {
        return amount.setScale(2).toPlainString();
    }

    private static String time(Instant instant) {
        return UTC_TIME.format(instant);
    }
}
