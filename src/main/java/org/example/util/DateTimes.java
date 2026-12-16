package org.example.util;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Datumi u bazi su UTC (DATETIME(6)); korisnik ih vidi i unosi po lokalnom vremenu općine (Sarajevo).
 */
public final class DateTimes {

    public static final ZoneId LOCAL_ZONE = ZoneId.of("Europe/Sarajevo");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy.");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm");

    private DateTimes() {
    }

    /** Početak lokalnog dana (00:00) izražen u UTC. */
    public static LocalDateTime startOfDayUtc(LocalDate localDate) {
        return localDate == null ? null : localDate.atStartOfDay(LOCAL_ZONE).withZoneSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();
    }

    /** Kraj lokalnog dana (23:59:59) izražen u UTC. */
    public static LocalDateTime endOfDayUtc(LocalDate localDate) {
        return localDate == null ? null : localDate.atTime(23, 59, 59).atZone(LOCAL_ZONE)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    /** UTC vrijednost iz baze → lokalni datum. */
    public static LocalDate toLocalDate(LocalDateTime utc) {
        return utc == null ? null : utc.atZone(ZoneOffset.UTC).withZoneSameInstant(LOCAL_ZONE).toLocalDate();
    }

    public static String formatDate(LocalDateTime utc) {
        return utc == null ? "" : toLocalDate(utc).format(DATE);
    }

    public static String formatDateTime(LocalDateTime utc) {
        return utc == null ? "" : utc.atZone(ZoneOffset.UTC).withZoneSameInstant(LOCAL_ZONE).format(DATE_TIME);
    }

    public static LocalDateTime nowUtc() {
        return nowUtc(Clock.systemUTC());
    }

    public static LocalDateTime nowUtc(Clock clock) {
        return LocalDateTime.now(clock.withZone(ZoneOffset.UTC));
    }
}
