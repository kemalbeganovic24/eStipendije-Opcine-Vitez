package org.example.service;

import org.example.model.VrstaRacuna;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class StudentValidationTest {

    @Test
    void acceptsJmbgWithMatchingLeapDayAndChecksum() {
        assertEquals("2902000990010", StudentValidation.jmbg(" 2902000990010 ", LocalDate.of(2000, 2, 29)));
    }

    @Test
    void rejectsInvalidJmbgFormatChecksumAndBirthDate() {
        LocalDate birth = LocalDate.of(2000, 2, 1);
        assertThrows(IllegalArgumentException.class, () -> StudentValidation.jmbg("010200099000", birth));
        assertThrows(IllegalArgumentException.class, () -> StudentValidation.jmbg("0102000990009", birth));
        assertThrows(IllegalArgumentException.class, () -> StudentValidation.jmbg("0102000990008", birth.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> StudentValidation.jmbg("0102000990008", LocalDate.now().plusYears(1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "8.25", "9.100", "10.00"})
    void acceptsGradeAverage(String value) {
        assertDoesNotThrow(() -> StudentValidation.average(new BigDecimal(value)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.99", "10.01", "8.125"})
    void rejectsInvalidAverage(String value) {
        assertThrows(IllegalArgumentException.class, () -> StudentValidation.average(new BigDecimal(value)));
    }

    @Test
    void acceptsOptionalAverageAndBankAccount() {
        assertDoesNotThrow(() -> StudentValidation.average(null));
        assertNull(StudentValidation.bankAccount(" ", null));
    }

    @Test
    void normalizesBankAccountFormats() {
        assertEquals("1234567890123428",
                StudentValidation.bankAccount("123-456-78901234-28", VrstaRacuna.DOMACI));
        assertEquals("BA391234567890123428",
                StudentValidation.bankAccount("ba39 1234 5678 9012 3428", VrstaRacuna.IBAN));
    }

    @Test
    void checksBankNumberLengthChecksumsAndMatchingType() {
        assertThrows(IllegalArgumentException.class,
                () -> StudentValidation.bankAccount("1234567890123429", VrstaRacuna.DOMACI));
        assertThrows(IllegalArgumentException.class,
                () -> StudentValidation.bankAccount("12345678901234", VrstaRacuna.DOMACI));
        assertThrows(IllegalArgumentException.class,
                () -> StudentValidation.bankAccount("BA381234567890123428", VrstaRacuna.IBAN));
        assertThrows(IllegalArgumentException.class,
                () -> StudentValidation.bankAccount("BA121234567890123429", VrstaRacuna.IBAN));
        assertThrows(IllegalArgumentException.class,
                () -> StudentValidation.bankAccount("BA391234567890123428", VrstaRacuna.DOMACI));
        assertThrows(IllegalArgumentException.class, () -> StudentValidation.bankAccount(null, VrstaRacuna.IBAN));
        assertThrows(IllegalArgumentException.class, () -> StudentValidation.bankAccount("1234567890123428", null));
    }
}
