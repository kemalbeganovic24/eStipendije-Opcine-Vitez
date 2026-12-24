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
            case OBJAVLJEN -> "Rezultati objavljeni";
            case ARHIVIRAN -> "Arhiviran";
        };
    }

    static String structureMessage(StatusKonkursa status) {
        return switch (status) {
            case NACRT -> "";
            case OTVOREN, ZATVOREN -> "Osnovni podaci, kategorije, kriteriji i dokumenti zaključani su nakon otvaranja konkursa.";
            case OBJAVLJEN -> "Rezultati su objavljeni. Podaci konkursa dostupni su samo za pregled.";
            case ARHIVIRAN -> "Konkurs je arhiviran i dostupan samo za pregled.";
        };
    }

    static String distributionMessage(StatusKonkursa status, boolean loaded, long pending, long activeMembers) {
        return switch (status) {
            case NACRT -> "Konkurs je u pripremi. Prijave se raspodjeljuju nakon zatvaranja.";
            case OTVOREN -> "Prijave se mogu raspodijeliti tek nakon zatvaranja konkursa.";
            case OBJAVLJEN -> "Rezultati su objavljeni. Nova raspodjela nije dozvoljena.";
            case ARHIVIRAN -> "Konkurs je arhiviran. Nova raspodjela nije dozvoljena.";
            case ZATVOREN -> !loaded ? "Pregled nije učitan. Osvježite podatke."
                    : pending == 0 ? "Nema novih podnesenih prijava za raspodjelu."
                    : activeMembers == 0 ? "Imenujte najmanje jednog aktivnog člana komisije."
                    : "Nedodijeljene podnesene prijave rasporedit će se ravnomjerno aktivnim članovima komisije.";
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