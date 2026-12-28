package org.example.controller;

import org.example.model.StatusZalbe;

/** Nazivi statusa žalbe i stavke liste za prikaz korisniku. */
final class AppealLabels {
    private AppealLabels() {}

    static String status(StatusZalbe status) {
        if (status == null) return "—";
        return switch (status) {
            case PODNESENA -> "Podnesena";
            case U_OBRADI -> "U obradi";
            case USVOJENA -> "Usvojena";
            case ODBIJENA -> "Odbijena";
        };
    }

    static String item(String status) {
        if (status == null) return "—";
        return switch (status) {
            case "OSTVARIO" -> "Ostvareno pravo";
            case "ISPOD_CRTE" -> "Ispod crte";
            case "ODBIJEN" -> "Odbijen";
            default -> status;
        };
    }
}
