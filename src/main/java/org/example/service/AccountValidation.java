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

    static String textWithLetters(String value, String label, int limit, boolean required) {
        String text = required ? required(value, label, limit) : optional(value, label, limit);
        if (text != null && text.codePoints().noneMatch(Character::isLetter)) {
            throw new IllegalArgumentException("Polje „" + label + "” mora sadržavati barem jedno slovo.");
        }
        return text;
    }

    static String personName(String value, String label, int limit, boolean required) {
        String name = required ? required(value, label, limit) : optional(value, label, limit);
        String part = "\\p{L}[\\p{L}\\p{M}]*+";
        if (name != null && !name.matches(part + "(?:(?:\\.? +|[’'.-])" + part + ")*\\.?")) {
            throw new IllegalArgumentException("U polju „" + label + "” koristite slova, razmak, crticu, "
                    + "tačku ili apostrof, npr. Ana-Maria.");
        }
        return name;
    }

    static String phone(String value, boolean required) {
        String phone = required ? required(value, "Telefon", 30) : optional(value, "Telefon", 30);
        if (phone != null && (!phone.matches("\\+?(?:[0-9]++|\\([0-9]+\\))(?:[ /.-]?(?:[0-9]++|\\([0-9]+\\)))*")
                || !phone.replaceAll("[^0-9]", "").matches("[0-9]{7,15}"))) {
            throw new IllegalArgumentException("Telefon mora imati od 7 do 15 cifara, npr. 061 123 456 ili +387 61 123 456.");
        }
        return phone;
    }

    static String username(String value) {
        String normalized = required(value, "Korisničko ime", 100);
        if (!normalized.matches("[\\p{L}\\p{M}0-9._-]{3,}") || normalized.codePoints().noneMatch(Character::isLetterOrDigit)) {
            throw new IllegalArgumentException("Korisničko ime mora imati najmanje 3 znaka. "
                    + "Unesite barem jedno slovo ili cifru. Dozvoljene su i tačka, crtica i donja crta.");
        }
        return normalized;
    }

    static String email(String value) {
        String normalized = required(value, "E-mail", 254);
        String atom = "[\\p{L}\\p{M}0-9!#$%&'*+/=?^_{}|~\\x60-]++";
        String domain = "[\\p{L}0-9](?:[\\p{L}0-9-]{0,61}[\\p{L}0-9])?";
        if (normalized.indexOf('@') > 64 || !normalized.matches(atom + "(?:\\." + atom + ")*@"
                + domain + "(?:\\." + domain + ")*\\.[\\p{L}]{2,63}")) {
            throw new IllegalArgumentException("Unesite ispravnu e-mail adresu, npr. ime.prezime@example.ba.");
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
