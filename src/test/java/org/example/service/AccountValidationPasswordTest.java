
package org.example.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AccountValidationPasswordTest {

    @Test
    void rejectsNullPassword() {
        assertThrows(IllegalArgumentException.class,
                () -> AccountValidation.password(null));
    }

    @Test
    void rejectsBlankPassword() {
        assertThrows(IllegalArgumentException.class,
                () -> AccountValidation.password("        "));
    }

    @Test
    void rejectsPasswordShorterThanEightCharacters() {
        assertThrows(IllegalArgumentException.class,
                () -> AccountValidation.password("Ab123!x"));
    }

    @Test
    void acceptsEightCharacterPassword() {
        assertDoesNotThrow(
                () -> AccountValidation.password("Ab123!xy"));
    }

    @Test
    void acceptsExactlySeventyTwoUtf8Bytes() {
        assertDoesNotThrow(
                () -> AccountValidation.password("a".repeat(72)));
    }

    @Test
    void rejectsMoreThanSeventyTwoUtf8Bytes() {
        assertThrows(IllegalArgumentException.class,
                () -> AccountValidation.password("a".repeat(73)));
    }

    @Test
    void countsUtf8BytesForUnicodePasswords() {
        assertDoesNotThrow(
                () -> AccountValidation.password("ž".repeat(36)));

        assertThrows(IllegalArgumentException.class,
                () -> AccountValidation.password("ž".repeat(37)));
    }
}
