package org.example.util;

/** Čita trajanje neaktivnosti (u minutama) iz postavke app.session-timeout-minutes. */
public final class InactivityTimeout {

    public static final int DEFAULT_MINUTES = 15;
    private static final int MIN_MINUTES = 1;
    private static final int MAX_MINUTES = 480;

    private InactivityTimeout() {
    }

    /** Prazna, nečitljiva ili neispravna vrijednost daje zadanih 15 minuta; granice su 1 do 480. */
    public static int minutes(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_MINUTES;
        }
        try {
            int value = Integer.parseInt(raw.strip());
            return value < MIN_MINUTES || value > MAX_MINUTES ? DEFAULT_MINUTES : value;
        } catch (NumberFormatException exception) {
            return DEFAULT_MINUTES;
        }
    }

    public static int configuredMinutes() {
        try {
            return minutes(AppConfig.get("app.session-timeout-minutes"));
        } catch (RuntimeException exception) {
            return DEFAULT_MINUTES;
        }
    }
}
