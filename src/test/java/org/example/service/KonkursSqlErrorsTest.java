package org.example.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class KonkursSqlErrorsTest {
    @ParameterizedTest
    @CsvSource({
            "1062, uq_kategorije_naziv, Kategorija",
            "1062, uq_kriteriji_opseg_naziv, Kriterij",
            "1062, uq_zahtjev_opseg, zahtjev za dokument",
            "1062, uq_skale_pocetak, Interval",
            "1062, nepoznat_kljuc, Zapis",
            "1451, parent, ne može se obrisati",
            "1452, child, ne postoji",
            "3819, check, granicama"
    })
    void constraintViolationsExplainTheProblemWithoutLeakingDatabaseDetails(
            int code, String constraint, String expected) {
        var sql = new SQLException("SQL: " + constraint, "23000", code);
        var error = assertThrows(IllegalArgumentException.class, () -> KonkursSqlErrors.translate(sql));
        assertTrue(error.getMessage().contains(expected));
        assertFalse(error.getMessage().contains("SQL:"));
    }

    @Test
    void onlyExplicitNonblankTriggerMessagesAreShownToUsers() {
        var signal = new SQLException("Nije dozvoljena izmjena.", "45000");
        var error = assertThrows(IllegalArgumentException.class, () -> KonkursSqlErrors.translate(signal));
        assertEquals(signal.getMessage(), error.getMessage());
        var empty = new SQLException("  ", "45000");
        assertSame(empty, KonkursSqlErrors.translate(empty));
        var other = new SQLException();
        assertSame(other, KonkursSqlErrors.translate(other));
    }
}
