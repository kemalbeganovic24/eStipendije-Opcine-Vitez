package org.example.controller;

import org.example.model.StatusKonkursa;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KonkursLabelsTest {
    @Test void publishedMeansPublishedResults() {
        assertEquals("Rezultati objavljeni", KonkursLabels.status(StatusKonkursa.OBJAVLJEN));
        assertTrue(KonkursLabels.structureMessage(StatusKonkursa.OBJAVLJEN).contains("samo za pregled"));
        assertTrue(KonkursLabels.distributionMessage(StatusKonkursa.OBJAVLJEN, true, 3, 2)
                .contains("nije dozvoljena"));
    }

    @Test void everyCompetitionStatusHasDistinctDistributionMessage() {
        var messages = java.util.Arrays.stream(StatusKonkursa.values())
                .map(status -> KonkursLabels.distributionMessage(status, true, 2, 1)).toList();
        assertEquals(StatusKonkursa.values().length, messages.stream().distinct().count());
    }

    @Test void closedContestExplainsEachUnavailableCondition() {
        var status = StatusKonkursa.ZATVOREN;
        assertTrue(KonkursLabels.distributionMessage(status, false, 0, 0).contains("Osvježite"));
        assertTrue(KonkursLabels.distributionMessage(status, true, 0, 2).contains("Nema novih"));
        assertTrue(KonkursLabels.distributionMessage(status, true, 5, 0).contains("Imenujte"));
        assertTrue(KonkursLabels.distributionMessage(status, true, 5, 2).contains("ravnomjerno"));
    }
}
