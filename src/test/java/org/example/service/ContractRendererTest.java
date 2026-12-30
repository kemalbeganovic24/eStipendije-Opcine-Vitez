package org.example.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContractRendererTest {
    @Test
    void placeholdersAreFilledAndUnknownOnesStay() {
        String text = ContractRenderer.render("Ugovor {{broj_ugovora}} za {{student_ime_prezime}} {{nepoznato}}",
                Map.of("broj_ugovora", "UG-1", "student_ime_prezime", "Amar Ogledic"));
        assertEquals("Ugovor UG-1 za Amar Ogledic {{nepoznato}}", text);
    }

    @Test
    void valuesWithSpecialCharactersAreInsertedLiterally() {
        assertEquals("Iznos $1 \\ test", ContractRenderer.render("Iznos {{broj_ugovora}}",
                Map.of("broj_ugovora", "$1 \\ test")));
    }

    @Test
    void unknownPlaceholdersAreReported() {
        var unknown = ContractRenderer.unknownPlaceholders("{{broj_ugovora}} {{pogresno}} {{ konkurs }}");
        assertEquals(1, unknown.size());
        assertTrue(unknown.contains("{{pogresno}}"));
    }

    @Test
    void defaultTemplateUsesOnlyKnownPlaceholders() {
        assertTrue(ContractRenderer.unknownPlaceholders(ContractTemplates.DEFAULT_TEXT).isEmpty());
    }

    @Test
    void termsAreValidated() {
        ContractService.validateTerms(new BigDecimal("150.00"), 10);
        assertThrows(IllegalArgumentException.class, () -> ContractService.validateTerms(BigDecimal.ZERO, 10));
        assertThrows(IllegalArgumentException.class, () -> ContractService.validateTerms(new BigDecimal("1.234"), 10));
        assertThrows(IllegalArgumentException.class, () -> ContractService.validateTerms(BigDecimal.TEN, 0));
        assertThrows(IllegalArgumentException.class, () -> ContractService.validateTerms(BigDecimal.TEN, 121));
    }
}
