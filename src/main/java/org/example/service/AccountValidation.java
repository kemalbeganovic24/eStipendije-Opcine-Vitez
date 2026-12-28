package org.example.service;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

final class AccountValidation {

    private AccountValidation() {
    }

    static String required(String value, String label, int maxLength) {
        String normalized = optional(value, label, maxLength);
        if (normalized == null) {
            throw new IllegalArgumentException("Popunite polje „" + label + "”.");
        }
        return normalized;
    }

    static String optional(String value, String label, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.codePointCount(0, normalized.length()) > maxLength) {
            throw new IllegalArgumentException("Polje „" + label + "” smije imati najviše " + maxLength + " znakova.");
        }
        return normalized;
    }

    static String username(String value) {
        String normalized = required(value, "Korisničko ime", 100);
        if (!normalized.matches("[\\p{L}\\p{M}0-9._-]{3,}")) {
            throw new IllegalArgumentException("Korisničko ime mora imati najmanje 3 znaka. "
                    + "Dozvoljeni su slova, cifre, tačka, crtica i donja crta.");
        }
        return normalized;
    }

    static String email(String value) {
        String normalized = required(value, "E-mail", 254);
        if (!normalized.matches("[^@\\s]+@[^@\\s.]+(?:\\.[^@\\s.]+)+")) {
            throw new IllegalArgumentException("Unesite ispravnu e-mail adresu.");
        }
        return normalized;
    }

    static void password(String value) {
        if (value == null || value.isBlank() || value.codePointCount(0, value.length()) < 8) {
            throw new IllegalArgumentException("Lozinka mora imati najmanje 8 znakova.");
        }
        if (value.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Lozinka smije imati najviše 72 bajta.");
        }
    }

    static SQLException duplicateAsValidation(SQLException exception) {
        if (exception.getErrorCode() == 1062 && exception.getMessage() != null) {
            String message = exception.getMessage();
            if (message.endsWith("uq_korisnici_username'")) {
                throw new IllegalArgumentException("Korisničko ime je već zauzeto.");
            }
            if (message.endsWith("uq_korisnici_email'")) {
                throw new IllegalArgumentException("E-mail adresa je već zauzeta.");
            }
            if (message.endsWith("uq_studenti_jmbg'")) {
                throw new IllegalArgumentException("Za uneseni JMBG već postoji račun.");
            }
        }
        return exception;
    }
}
