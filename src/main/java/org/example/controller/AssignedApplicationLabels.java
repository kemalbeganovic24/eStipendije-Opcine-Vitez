package org.example.controller;

import org.example.model.StatusDodjele;
import org.example.model.StatusPrijave;

final class AssignedApplicationLabels {
    private AssignedApplicationLabels() {}

    static String application(StatusPrijave status) {
        return switch (status) {
            case DRAFT -> "Nacrt";
            case PODNESENA -> "Podnesena";
            case U_PROVJERI -> "U provjeri";
            case DOPUNA_TRAZENA -> "Dopuna tražena";
            case PROVJERENA -> "Provjerena";
            case BODOVANA -> "Bodovana";
            case NA_RANG_LISTI -> "Na rang-listi";
            case ZALBA -> "Žalba";
            case ODOBRENA -> "Odobrena";
            case ODBIJENA -> "Odbijena";
            case KONACNA -> "Konačna";
            case POVUCENA -> "Povučena";
        };
    }

    static String assignment(StatusDodjele status) {
        return switch (status) {
            case DODIJELJENA -> "Dodijeljena";
            case U_OBRADI -> "U obradi";
            case ZAVRSENA -> "Završena";
            case OTKAZANA -> "Otkazana";
        };
    }
}
