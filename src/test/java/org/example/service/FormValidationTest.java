package org.example.service;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class FormValidationTest {
    @Test
    void acceptsLocalNamesAndOptionalFields() {
        assertEquals("Šehić-Džafić", AccountValidation.personName(" Šehić-Džafić ", "Prezime", 100, true));
        assertEquals("O’Neil", AccountValidation.personName("O’Neil", "Prezime", 100, true));
        assertNull(AccountValidation.phone(" ", false));
        assertNull(AccountValidation.personName(null, "Ime roditelja", 100, false));
        assertEquals("ime+test@example.ba", AccountValidation.email("ime+test@example.ba"));
        assertThrows(IllegalArgumentException.class, () -> AccountValidation.username("..."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "Ana2", "Ana--Marija", "-Ana", "  "})
    void identifiesInvalidName(String name) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> AccountValidation.personName(name, "Ime", 100, true));
        assertTrue(error.getMessage().contains("Ime"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a..b@test.ba", ".a@test.ba", "a@-test.ba", "a@test..ba", "a@test.123"})
    void rejectsMalformedEmail(String email) {
        assertThrows(IllegalArgumentException.class, () -> AccountValidation.email(email));
    }

    @ParameterizedTest
    @ValueSource(strings = {"061", "061abc123456", "1234567890123456", "061+123456", "(061 123 456"})
    void rejectsInvalidContactPhone(String phone) {
        var input = new ApplicationDraft.Contact("Šemsa", "Ulica 2", "Vitez", "Vitez", phone);
        assertThrows(IllegalArgumentException.class, input::validated);
    }

    @Test
    void checksPlaceAndStudyFields() {
        assertEquals("+387 61 123 456", AccountValidation.phone("+387 61 123 456", true));
        assertEquals("061/123-456", AccountValidation.phone("061/123-456", true));
        assertThrows(IllegalArgumentException.class, () ->
                new ApplicationDraft.Contact("Ana", "Ulica 2", "123", "Vitez", "061123456").validated());
        assertThrows(IllegalArgumentException.class, () ->
                new ApplicationDraft.Studies("UNSA", "---", "IT", org.example.model.CiklusStudija.I, 1, BigDecimal.TEN).validated());
    }

    @Test
    void acceptsDecimalCommaAndRejectsExponent() {
        assertEquals(new BigDecimal("8.5"), KonkursValidation.decimal("8,5", "Prosjek", BigDecimal.ONE, BigDecimal.TEN, 2));
        assertThrows(IllegalArgumentException.class, () ->
                KonkursValidation.decimal("1e1", "Prosjek", BigDecimal.ONE, BigDecimal.TEN, 2));
    }
}
