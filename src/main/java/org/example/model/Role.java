package org.example.model;

public enum Role {
    ADMIN("Administrator"),
    KOMISIJA("Član komisije"),
    STUDENT("Student");

    private final String displayName;

    Role(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static Role fromSifra(String sifra) {
        if (sifra == null) {
            throw new IllegalArgumentException("Šifra uloge je null.");
        }
        return Role.valueOf(sifra.trim().toUpperCase());
    }
}