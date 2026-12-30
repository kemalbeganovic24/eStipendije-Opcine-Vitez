package org.example.controller;

import org.example.model.StatusIsplate;
import org.example.model.StatusUgovora;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Nazivi i pomoćne funkcije za ekrane ugovora i isplata. */
final class ContractLabels {
    private ContractLabels() {}

    static String status(StatusUgovora status) {
        return switch (status) {
            case NACRT -> "Nacrt";
            case PRIPREMLJEN -> "Pripremljen";
            case POTPISAN -> "Potpisan";
            case AKTIVAN -> "Aktivan";
            case ZAVRSEN -> "Završen";
            case RASKINUT -> "Raskinut";
        };
    }

    /** Planirana rata čiji je datum prošao prikazuje se kao dospjela. */
    static String payment(StatusIsplate status, LocalDate planned) {
        if (status == StatusIsplate.PLANIRANA && planned != null && !planned.isAfter(LocalDate.now())) {
            return "Dospjela";
        }
        return switch (status) {
            case PLANIRANA -> "Planirana";
            case DOSPJELA -> "Dospjela";
            case ISPLACENA -> "Isplaćena";
            case OTKAZANA -> "Otkazana";
        };
    }

    static String money(BigDecimal amount) {
        return amount == null ? "—" : amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " KM";
    }

    static BigDecimal parseAmount(String text) {
        try {
            return new BigDecimal(text == null ? "" : text.strip().replace(',', '.'));
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Unesite ispravan iznos, npr. 150 ili 150,50.");
        }
    }

    static int parseInt(String text, String message) {
        try {
            return Integer.parseInt(text == null ? "" : text.strip());
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(message);
        }
    }
}
