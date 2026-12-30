package dev.coreledger.ledger.statement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CsvStatementRendererTest {

    @Test
    void neutralisesTextThatASpreadsheetWouldRunAsAFormula() {
        assertThat(CsvStatementRenderer.safe("=HYPERLINK(\"http://evil\")")).startsWith("'=");
        assertThat(CsvStatementRenderer.safe("+1+1")).isEqualTo("'+1+1");
        assertThat(CsvStatementRenderer.safe("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(CsvStatementRenderer.safe("Rent - March")).isEqualTo("Rent - March");
    }
}
