package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;

import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ClaimCsvTest {

    final User customer = new User("ana@example.com", "hash", "Ana Müller", Role.CUSTOMER);
    final User adjuster = new User("sam@example.com", "hash", "Sam", Role.ADJUSTER);

    Claim claim(String description) {
        Claim claim = new Claim("CLM-000001", customer, ClaimType.AUTO, LocalDate.of(2026, 11, 28), description,
                new BigDecimal("1450.5"));
        claim.backdateForDemo(ClaimStatus.SUBMITTED, Instant.parse("2026-11-29T08:30:00Z"));
        return claim;
    }

    String write(ClaimCsv.Row... rows) throws Exception {
        var out = new StringWriter();
        ClaimCsv.write(List.of(rows), out);
        return out.toString();
    }

    @Test
    void startsWithAByteOrderMarkAndTheHeaderSoExcelReadsUtf8() throws Exception {
        String csv = write();

        assertThat(csv).isEqualTo("\uFEFFReference,Status,Type,Incident date,Amount claimed,Customer name,"
                + "Customer email,Description,Reviewer,Submitted at (UTC),Decided at (UTC),Decision note\r\n");
    }

    @Test
    void writesAnOpenClaimWithPlainNumbersAndDatesAndEmptyDecision() throws Exception {
        String csv = write(new ClaimCsv.Row(claim("Rear-ended at a red light on the way to work."), null));

        assertThat(csv.lines().toList().get(1)).isEqualTo("CLM-000001,Submitted,Auto,2026-11-28,1450.50,Ana Müller,"
                + "ana@example.com,Rear-ended at a red light on the way to work.,,2026-11-29 08:30:00,,");
    }

    @Test
    void writesADecisionWithItsTimeAndNote() throws Exception {
        Claim claim = claim("Rear-ended at a red light on the way to work.");
        claim.moveTo(ClaimStatus.IN_REVIEW, adjuster, null, Instant.parse("2026-11-30T09:00:00Z"));
        ClaimEvent rejection =
                claim.moveTo(ClaimStatus.REJECTED, adjuster, "Not covered", Instant.parse("2026-12-01T10:15:00Z"));

        String csv = write(new ClaimCsv.Row(claim, rejection));

        assertThat(csv.lines().toList().get(1))
                .startsWith("CLM-000001,Rejected,Auto,")
                .endsWith(",Sam,2026-11-29 08:30:00,2026-12-01 10:15:00,Not covered");
    }

    @Test
    void quotesFieldsWithCommasQuotesOrLineBreaks() {
        assertThat(ClaimCsv.cell("plain")).isEqualTo("plain");
        assertThat(ClaimCsv.cell("a, b")).isEqualTo("\"a, b\"");
        assertThat(ClaimCsv.cell("the \"red\" car")).isEqualTo("\"the \"\"red\"\" car\"");
        assertThat(ClaimCsv.cell("line one\nline two")).isEqualTo("\"line one\nline two\"");
        assertThat(ClaimCsv.cell("line one\r\nline two")).isEqualTo("\"line one\r\nline two\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"=HYPERLINK(\"http://evil.example\")", "+1+1", "-2+3", "@SUM(A1)", "\tcmd", "\rcmd"})
    void textThatWouldStartAFormulaIsShownAsText(String value) {
        String cell = ClaimCsv.cell(value);
        // Quoted when the value holds a quote or line break; the ' comes first inside the quotes either way
        String unquoted = cell.startsWith("\"") ? cell.substring(1) : cell;
        assertThat(unquoted).startsWith("'" + value.charAt(0));
    }

    @Test
    void aFormulaInADescriptionCantRunWhenTheFileIsOpened() throws Exception {
        String csv = write(new ClaimCsv.Row(claim("=HYPERLINK(\"http://evil.example\", \"Click for details\")"), null));

        assertThat(csv).contains(",\"'=HYPERLINK(\"\"http://evil.example\"\", \"\"Click for details\"\")\",");
    }

    @ParameterizedTest
    @ValueSource(strings = {" =1+1", "   @SUM(A1)", " \t+1"})
    void leadingSpacesDontHideAFormulaFromImportersThatTrimThem(String value) {
        assertThat(ClaimCsv.cell(value)).isEqualTo("'" + value);
    }

    @Test
    void blankTextIsLeftAlone() {
        assertThat(ClaimCsv.cell("   ")).isEqualTo("   ");
    }

    @Test
    void textWithAFormulaCharacterLaterOnIsLeftAlone() {
        assertThat(ClaimCsv.cell("Cost was 2+2=4")).isEqualTo("Cost was 2+2=4");
    }
}
