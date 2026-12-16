package org.example.service;

import org.example.model.StatusKonkursa;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KonkursStatusRulesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

    private static KonkursStatusRules.Readiness ready() {
        return new KonkursStatusRules.Readiness(2, 10, 20, 3, 0, 4, 2, NOW.plusDays(10));
    }

    @Test
    void allowsOnlyNextStep() {
        assertTrue(KonkursStatusRules.canSetManually(StatusKonkursa.NACRT, StatusKonkursa.OTVOREN));
        assertTrue(KonkursStatusRules.canSetManually(StatusKonkursa.OTVOREN, StatusKonkursa.ZATVOREN));
        assertFalse(KonkursStatusRules.canSetManually(StatusKonkursa.NACRT, StatusKonkursa.ZATVOREN));
        assertFalse(KonkursStatusRules.canSetManually(StatusKonkursa.ZATVOREN, StatusKonkursa.OTVOREN));
        assertFalse(KonkursStatusRules.canSetManually(StatusKonkursa.OTVOREN, StatusKonkursa.NACRT));
        assertFalse(KonkursStatusRules.canSetManually(StatusKonkursa.OTVOREN, StatusKonkursa.OTVOREN));
    }

    @Test
    void publishingAndArchivingAreNotManualYet() {
        assertFalse(KonkursStatusRules.canSetManually(StatusKonkursa.ZATVOREN, StatusKonkursa.OBJAVLJEN));
        assertFalse(KonkursStatusRules.canSetManually(StatusKonkursa.OBJAVLJEN, StatusKonkursa.ARHIVIRAN));
        assertTrue(KonkursStatusRules.canTransition(StatusKonkursa.ZATVOREN, StatusKonkursa.OBJAVLJEN));
    }

    @Test
    void nullStatusIsNotATransition() {
        assertFalse(KonkursStatusRules.canTransition(null, StatusKonkursa.OTVOREN));
        assertFalse(KonkursStatusRules.canTransition(StatusKonkursa.NACRT, null));
    }

    @Test
    void onlyDraftStructureIsEditable() {
        assertTrue(KonkursStatusRules.isStructureEditable(StatusKonkursa.NACRT));
        assertFalse(KonkursStatusRules.isStructureEditable(StatusKonkursa.OTVOREN));
        assertFalse(KonkursStatusRules.isStructureEditable(StatusKonkursa.ZATVOREN));
    }

    @Test
    void committeeIsEditableUntilPublished() {
        assertTrue(KonkursStatusRules.isCommitteeEditable(StatusKonkursa.NACRT));
        assertTrue(KonkursStatusRules.isCommitteeEditable(StatusKonkursa.OTVOREN));
        assertTrue(KonkursStatusRules.isCommitteeEditable(StatusKonkursa.ZATVOREN));
        assertFalse(KonkursStatusRules.isCommitteeEditable(StatusKonkursa.OBJAVLJEN));
        assertFalse(KonkursStatusRules.isCommitteeEditable(StatusKonkursa.ARHIVIRAN));
    }

    @Test
    void completeCompetitionHasNoProblems() {
        assertTrue(KonkursStatusRules.problemsForOpening(ready(), NOW).isEmpty());
    }

    @Test
    void emptyCompetitionListsEveryMissingPart() {
        var empty = new KonkursStatusRules.Readiness(0, 0, 20, 0, 0, 0, 0, NOW.plusDays(1));
        List<String> problems = KonkursStatusRules.problemsForOpening(empty, NOW);
        assertEquals(4, problems.size());
    }

    @Test
    void quotaAboveScholarshipCountBlocksOpening() {
        var r = new KonkursStatusRules.Readiness(2, 25, 20, 3, 0, 4, 2, NOW.plusDays(10));
        assertEquals(1, KonkursStatusRules.problemsForOpening(r, NOW).size());
    }

    @Test
    void scaleWithoutBandsBlocksOpening() {
        var r = new KonkursStatusRules.Readiness(2, 10, 20, 3, 1, 4, 2, NOW.plusDays(10));
        assertEquals(1, KonkursStatusRules.problemsForOpening(r, NOW).size());
    }

    @Test
    void expiredDeadlineBlocksOpening() {
        var r = new KonkursStatusRules.Readiness(2, 10, 20, 3, 0, 4, 2, NOW.minusSeconds(1));
        assertEquals(1, KonkursStatusRules.problemsForOpening(r, NOW).size());
        var noDate = new KonkursStatusRules.Readiness(2, 10, 20, 3, 0, 4, 2, null);
        assertEquals(1, KonkursStatusRules.problemsForOpening(noDate, NOW).size());
    }
}