package org.example.controller;

import org.example.model.Konkurs;
import org.example.model.StatusKonkursa;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KonkursFilterTest {

    private final Konkurs competition = new Konkurs();

    KonkursFilterTest() {
        competition.setNaziv("Općinske stipendije za učenike");
        competition.setAkademskaGodina("2026/2027");
        competition.setStatus(StatusKonkursa.OTVOREN);
    }

    @Test
    void blankSearchAndNoFiltersShowEveryStatus() {
        for (StatusKonkursa status : StatusKonkursa.values()) {
            competition.setStatus(status);
            assertTrue(new KonkursFilter("   ", null, null).test(competition));
        }
    }

    @Test
    void matchesPartOfNameWithoutCaseOrDiacritics() {
        assertTrue(new KonkursFilter("  OPCINSKE  ", null, null).test(competition));
        assertTrue(new KonkursFilter("UČEN", null, null).test(competition));
        assertFalse(new KonkursFilter("studenti", null, null).test(competition));
    }

    @Test
    void searchMatchesPartialYearButYearFilterRequiresExactMatch() {
        assertTrue(new KonkursFilter("2026", null, null).test(competition));
        assertFalse(new KonkursFilter("", null, "2026").test(competition));
    }

    @Test
    void requiresAllActiveCriteriaToMatch() {
        assertTrue(new KonkursFilter("stip", StatusKonkursa.OTVOREN, "2026/2027").test(competition));
        assertFalse(new KonkursFilter("stip", StatusKonkursa.NACRT, "2026/2027").test(competition));
        assertFalse(new KonkursFilter("stip", StatusKonkursa.OTVOREN, "2025/2026").test(competition));
        assertFalse(new KonkursFilter("drugi", StatusKonkursa.OTVOREN, "2026/2027").test(competition));
    }
}
