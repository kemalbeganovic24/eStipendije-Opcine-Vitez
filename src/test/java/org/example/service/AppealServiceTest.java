package org.example.service;

import org.example.dao.AppealDao;
import org.example.model.StatusZalbe;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppealServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 28, 12, 0);

    private static AppealDao.StudentRow row(LocalDateTime deadline, Long appealId) {
        return new AppealDao.StudentRow(1, "STIP-1", "Konkurs", "Kategorija", 5, 1, 3,
                new BigDecimal("50.00"), "OSTVARIO", deadline, NOW, appealId,
                appealId == null ? null : StatusZalbe.PODNESENA, null, null, null);
    }

    @Test
    void appealIsAllowedUntilDeadlineOnly() {
        assertTrue(AppealService.canAppeal(row(NOW.plusDays(1), null)));
        assertTrue(AppealService.canAppeal(row(NOW, null)));
        assertFalse(AppealService.canAppeal(row(NOW.minusSeconds(1), null)));
        assertFalse(AppealService.canAppeal(row(null, null)));
    }

    @Test
    void secondAppealOnTheSameListIsNotOffered() {
        assertFalse(AppealService.canAppeal(row(NOW.plusDays(1), 9L)));
    }

    @Test
    void textIsTrimmedAndValidated() {
        assertEquals("Neslažem se", AppealService.normalizeText("  Neslažem se \n", "x"));
        assertThrows(IllegalArgumentException.class, () -> AppealService.normalizeText("   ", "Unesite tekst."));
        assertThrows(IllegalArgumentException.class, () -> AppealService.normalizeText(null, "Unesite tekst."));
        assertThrows(IllegalArgumentException.class,
                () -> AppealService.normalizeText("a".repeat(AppealService.MAX_TEXT_LENGTH + 1), "x"));
    }
}
