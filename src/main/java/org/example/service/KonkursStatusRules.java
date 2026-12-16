package org.example.service;

import org.example.model.StatusKonkursa;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** Pravila životnog ciklusa konkursa. Nema pristupa bazi, pa se lako testira. */
final class KonkursStatusRules {

    private static final Map<StatusKonkursa, StatusKonkursa> NEXT = Map.of(
            StatusKonkursa.NACRT, StatusKonkursa.OTVOREN,
            StatusKonkursa.OTVOREN, StatusKonkursa.ZATVOREN,
            StatusKonkursa.ZATVOREN, StatusKonkursa.OBJAVLJEN,
            StatusKonkursa.OBJAVLJEN, StatusKonkursa.ARHIVIRAN);

    /** Statusi koje administrator smije postaviti ručno u verziji 0.3 (OBJAVLJEN i ARHIVIRAN dolaze s rang-listom). */
    private static final EnumSet<StatusKonkursa> MANUAL_TARGETS =
            EnumSet.of(StatusKonkursa.OTVOREN, StatusKonkursa.ZATVOREN);

    private KonkursStatusRules() {
    }

    /** Dozvoljen je samo sljedeći korak, bez preskakanja i povratka. */
    static boolean canTransition(StatusKonkursa from, StatusKonkursa to) {
        return from != null && to != null && NEXT.get(from) == to;
    }

    static boolean canSetManually(StatusKonkursa from, StatusKonkursa to) {
        return canTransition(from, to) && MANUAL_TARGETS.contains(to);
    }

    /** Podaci konkursa, kategorije, kriteriji i zahtjevi se mijenjaju samo dok je konkurs nacrt. */
    static boolean isStructureEditable(StatusKonkursa status) {
        return status == StatusKonkursa.NACRT;
    }

    /** Komisija se može mijenjati do objave rezultata. */
    static boolean isCommitteeEditable(StatusKonkursa status) {
        return status == StatusKonkursa.NACRT || status == StatusKonkursa.OTVOREN
                || status == StatusKonkursa.ZATVOREN;
    }

    record Readiness(int activeCategories, long quotaSum, long scholarshipCount, int activeCriteria,
                     int scaleCriteriaWithoutBands, int activeRequirements, int activeCommitteeMembers,
                     LocalDateTime endsAtUtc) {
    }

    /** Šta još nedostaje da se konkurs može otvoriti (prazna lista = spreman). */
    static List<String> problemsForOpening(Readiness r, LocalDateTime nowUtc) {
        List<String> problems = new ArrayList<>();
        if (r.activeCategories() == 0) {
            problems.add("Dodajte najmanje jednu aktivnu kategoriju.");
        } else if (r.quotaSum() > r.scholarshipCount()) {
            problems.add("Zbir kvota kategorija (" + r.quotaSum() + ") veći je od ukupnog broja stipendija ("
                    + r.scholarshipCount() + ").");
        }
        if (r.activeCriteria() == 0) {
            problems.add("Dodajte najmanje jedan aktivan kriterij bodovanja.");
        }
        if (r.scaleCriteriaWithoutBands() > 0) {
            problems.add(r.scaleCriteriaWithoutBands() == 1
                    ? "Jedan kriterij sa skalom nema nijedan interval."
                    : r.scaleCriteriaWithoutBands() + " kriterija sa skalom nemaju nijedan interval.");
        }
        if (r.activeRequirements() == 0) {
            problems.add("Dodajte najmanje jedan zahtijevani dokument.");
        }
        if (r.activeCommitteeMembers() == 0) {
            problems.add("Imenujte najmanje jednog člana komisije.");
        }
        if (r.endsAtUtc() == null || !r.endsAtUtc().isAfter(nowUtc)) {
            problems.add("Rok konkursa je već prošao. Promijenite datum završetka.");
        }
        return problems;
    }
}