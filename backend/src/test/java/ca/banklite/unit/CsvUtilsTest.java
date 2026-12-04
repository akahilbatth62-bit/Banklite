package ca.banklite.unit;

import ca.banklite.service.CsvUtils;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class CsvUtilsTest {

    @ParameterizedTest
    @ValueSource(strings = {"=1+1", "+SUM(A1)", "-2+3", "@cmd", "=HYPERLINK(\"http://x\")"})
    void neutralisesFormulaInjection(String malicious) {
        String cell = CsvUtils.textCell(malicious);
        // the cell may additionally be wrapped in quotes when it contains a quote character
        assertThat(cell.startsWith("\"") ? cell.substring(1) : cell).startsWith("'" + malicious.charAt(0));
    }

    @Test
    void quotesCommasAndDoublesQuotes() {
        assertThat(CsvUtils.textCell("Rent, December")).isEqualTo("\"Rent, December\"");
        assertThat(CsvUtils.textCell("The \"big\" one")).isEqualTo("\"The \"\"big\"\" one\"");
        assertThat(CsvUtils.textCell("line1\nline2")).isEqualTo("\"line1\nline2\"");
    }

    @Test
    void handlesEmptyAndPlainValues() {
        assertThat(CsvUtils.textCell(null)).isEmpty();
        assertThat(CsvUtils.textCell("")).isEmpty();
        assertThat(CsvUtils.textCell("Tim Hortons")).isEqualTo("Tim Hortons");
    }
}
