package org.example.service;

import org.example.service.Ranking.Candidate;
import org.example.service.Ranking.TieBreaker;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RankingTest {
    private static Candidate candidate(long id, String total, String average, String income, int year, int day) {
        return new Candidate(id, new BigDecimal(total), new BigDecimal(average), new BigDecimal(income), year,
                LocalDateTime.of(2026, 12, day, 10, 0), "Ime" + id, "Prezime" + id);
    }

    @Test
    void higherTotalWinsAndTiesFollowConfiguredRulesInOrder() {
        var entries = Ranking.rank(List.of(
                candidate(1, "80", "8.0", "300", 2, 5),
                candidate(2, "90", "8.0", "300", 2, 5),
                candidate(3, "80", "9.0", "300", 2, 5),
                candidate(4, "80", "9.0", "200", 2, 5),
                candidate(5, "80", "9.0", "200", 2, 3)), List.of());

        assertEquals(List.of(2L, 5L, 4L, 3L, 1L),
                entries.stream().map(e -> e.candidate().applicationId()).toList());
        assertEquals(List.of(1, 2, 3, 4, 5), entries.stream().map(Ranking.Entry::position).toList());
        assertNull(entries.get(0).appliedTieBreaker());
        assertNull(entries.get(1).appliedTieBreaker());
        assertEquals(TieBreaker.RANIJE_VRIJEME_PRIJAVE, entries.get(2).appliedTieBreaker());
        assertEquals(TieBreaker.NIZI_PRIHOD_PO_CLANU, entries.get(3).appliedTieBreaker());
        assertEquals(TieBreaker.VISI_PROSJEK, entries.get(4).appliedTieBreaker());
    }

    @Test
    void ruleOrderFromDatabaseChangesTheOutcome() {
        var lowIncome = candidate(1, "80", "7.0", "100", 2, 5);
        var highAverage = candidate(2, "80", "9.5", "900", 2, 5);

        var byAverage = Ranking.rank(List.of(lowIncome, highAverage),
                List.of(TieBreaker.VISI_PROSJEK, TieBreaker.NIZI_PRIHOD_PO_CLANU));
        assertEquals(2L, byAverage.getFirst().candidate().applicationId());

        var byIncome = Ranking.rank(List.of(lowIncome, highAverage),
                List.of(TieBreaker.NIZI_PRIHOD_PO_CLANU, TieBreaker.VISI_PROSJEK));
        assertEquals(1L, byIncome.getFirst().candidate().applicationId());
        assertEquals(TieBreaker.NIZI_PRIHOD_PO_CLANU, byIncome.get(1).appliedTieBreaker());
    }

    @Test
    void missingValuesRankLastAndIdenticalCandidatesKeepAStableOrder() {
        var unknownIncome = new Candidate(1, new BigDecimal("80"), new BigDecimal("8"), null, 2,
                LocalDateTime.of(2026, 12, 5, 10, 0), "A", "A");
        var knownIncome = candidate(2, "80", "8", "500", 2, 5);
        var first = Ranking.rank(List.of(unknownIncome, knownIncome), List.of(TieBreaker.NIZI_PRIHOD_PO_CLANU));
        assertEquals(2L, first.getFirst().candidate().applicationId());

        var twinA = candidate(7, "80", "8", "500", 2, 5);
        var twinB = candidate(6, "80", "8", "500", 2, 5);
        var twins = Ranking.rank(List.of(twinA, twinB), List.of());
        assertEquals(6L, twins.getFirst().candidate().applicationId());
        assertNull(twins.get(1).appliedTieBreaker());
    }
}
