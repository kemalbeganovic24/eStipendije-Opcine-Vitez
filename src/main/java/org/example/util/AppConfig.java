package org.example.util;

/**
 * Opcione postavke aplikacije (npr. app.initial-admin-password).
 * Cita ih DatabaseConfig: application.properties + opcioni application-local.properties.
 */
public final class AppConfig {

    private AppConfig() {
    }

    /** Vraca vrijednost ili null ako kljuc ne postoji / varijabla okruzenja nije postavljena. */
    public static String get(String key) {
        return DatabaseConfig.getOptional(key);
    }
}