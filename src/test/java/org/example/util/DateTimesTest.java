package org.example.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DateTimesTest {

    @Test
    void winterDayStartsOneHourBeforeMidnightUtc() {
        // zimi je Sarajevo UTC+1
        assertEquals(LocalDateTime.of(2026, 11, 30, 23, 0), DateTimes.startOfDayUtc(LocalDate.of(2026, 12, 1)));
        assertEquals(LocalDateTime.of(2026, 12, 1, 22, 59, 59), DateTimes.endOfDayUtc(LocalDate.of(2026, 12, 1)));
    }

    @Test
    void summerDayStartsTwoHoursBeforeMidnightUtc() {
        assertEquals(LocalDateTime.of(2026, 6, 30, 22, 0), DateTimes.startOfDayUtc(LocalDate.of(2026, 7, 1)));
    }

    @Test
    void roundTripKeepsLocalDate() {
        LocalDate date = LocalDate.of(2026, 12, 31);
        assertEquals(date, DateTimes.toLocalDate(DateTimes.startOfDayUtc(date)));
        assertEquals(date, DateTimes.toLocalDate(DateTimes.endOfDayUtc(date)));
    }

    @Test
    void nullsStayNull() {
        assertNull(DateTimes.startOfDayUtc(null));
        assertNull(DateTimes.endOfDayUtc(null));
        assertNull(DateTimes.toLocalDate(null));
        assertEquals("", DateTimes.formatDate(null));
    }

    @Test
    void formatsLocalDate() {
        assertEquals("01.12.2026.", DateTimes.formatDate(LocalDateTime.of(2026, 11, 30, 23, 0)));
    }
}
