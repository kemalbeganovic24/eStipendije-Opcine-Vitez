package org.example.controller;

import org.example.model.CiklusStudija;
import org.example.model.OdnosiSeNa;
import org.example.model.StatusKonkursa;
import org.example.model.TipKriterija;

import java.math.BigDecimal;

/** Tekstovi za prikaz u ekranima konkursa. */
final class KonkursLabels {

    private KonkursLabels() {
    }

    static String status(StatusKonkursa status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case NACRT -> "Nacrt";
            case OTVOREN -> "Otvoren";
            case ZATVOREN -> "Zatvoren";
            case OBJAVLJEN -> "Objavljen";
            case ARHIVIRAN -> "Arhiviran";
        };
    }

    static String criterionType(TipKriterija type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case FORMULA -> "Formula";
            case SKALA -> "Skala";
            case DA_NE -> "Da/Ne";
        };
    }

    static String appliesTo(OdnosiSeNa target) {
        if (target == null) {
            return "";
        }
        return switch (target) {
            case STUDENT -> "Student";
            case CLAN_DOMACINSTVA -> "Član domaćinstva";
            case SVI_PUNOLJETNI -> "Svi punoljetni članovi";
        };
    }

    static String cycle(CiklusStudija cycle) {
        return cycle == null ? "Svi" : cycle.name() + ". ciklus";
    }

    static String number(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    static String yesNo(boolean value) {
        return value ? "Da" : "Ne";
    }
}