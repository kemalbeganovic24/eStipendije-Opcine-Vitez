package org.example.service;

import org.example.model.VrstaRacuna;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

final class StudentValidation {

    private StudentValidation() {
    }

    static String jmbg(String value, LocalDate birthDate) {
        String jmbg = value == null ? "" : value.strip();
        if (!jmbg.matches("[0-9]{13}")) {
            throw new IllegalArgumentException("JMBG mora sadržavati tačno 13 cifara.");
        }
        if (birthDate == null || birthDate.getYear() < 1000 || birthDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Unesite važeći datum rođenja.");
        }
        String birthPrefix = String.format(Locale.ROOT, "%02d%02d%03d", birthDate.getDayOfMonth(),
                birthDate.getMonthValue(), birthDate.getYear() % 1000);
        if (!jmbg.startsWith(birthPrefix)) {
            throw new IllegalArgumentException("Datum rođenja se ne podudara s JMBG-om.");
        }
        int sum = 0;
        for (int i = 0; i < 6; i++) {
            int digitPair = (jmbg.charAt(i) - '0') + (jmbg.charAt(i + 6) - '0');
            sum += (7 - i) * digitPair;
        }
        int check = 11 - sum % 11;
        if (jmbg.charAt(12) - '0' != (check > 9 ? 0 : check)) {
            throw new IllegalArgumentException("Kontrolna cifra JMBG-a nije ispravna.");
        }
        return jmbg;
    }

    static void average(BigDecimal value) {
        if (value != null && (value.compareTo(BigDecimal.ONE) < 0 || value.compareTo(BigDecimal.TEN) > 0
                || value.stripTrailingZeros().scale() > 2)) {
            throw new IllegalArgumentException("Prosjek mora biti između 1 i 10, s najviše dvije decimale.");
        }
    }

    static String bankAccount(String value, VrstaRacuna type) {
        boolean empty = value == null || value.isBlank();
        if (empty && type == null) {
            return null;
        }
        if (empty || type == null) {
            throw new IllegalArgumentException("Unesite broj i odaberite vrstu računa.");
        }
        String account = value.replaceAll("[\\p{Zs}\\t]", "").toUpperCase(Locale.ROOT);
        if (type == VrstaRacuna.DOMACI) {
            account = account.replace("-", "");
            if (!account.matches("[0-9]{16}") || !validDomestic(account)) {
                throw new IllegalArgumentException("Domaći račun mora imati 16 cifara i ispravan kontrolni broj.");
            }
        } else if (!account.matches("BA[0-9]{18}") || !validDomestic(account.substring(4))
                || !validCheckDigits(account.substring(2, 4))
                || mod97(account.substring(4) + "1110" + account.substring(2, 4)) != 1) {
            throw new IllegalArgumentException("Unesite ispravan IBAN iz BiH s oznakom BA i 18 cifara.");
        }
        return account;
    }

    private static boolean validDomestic(String account) {
        return validCheckDigits(account.substring(14)) && mod97(account) == 1;
    }

    private static boolean validCheckDigits(String digits) {
        int check = Integer.parseInt(digits);
        return check >= 2 && check <= 98;
    }

    private static int mod97(String digits) {
        int rest = 0;
        for (int i = 0; i < digits.length(); i++) {
            rest = (rest * 10 + digits.charAt(i) - '0') % 97;
        }
        return rest;
    }
}
