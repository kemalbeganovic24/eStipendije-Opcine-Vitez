package ba.vitez.estipendija.model;

/**
 * Tri uloge sistema. Nazivi odgovaraju koloni uloge.sifra u bazi.
 * STUDENT je ujedno kandidat (podaci studenta su u tabeli kandidati).
 */
public enum Role {
    ADMIN("Administrator"),
    KOMISIJA("Komisija"),
    STUDENT("Student");

    private final String displayName;

    Role(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
