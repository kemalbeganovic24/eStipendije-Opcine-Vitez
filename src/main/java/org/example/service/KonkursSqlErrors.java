package org.example.service;

import java.sql.SQLException;

/** Pretvara greške baze u poruke koje korisnik razumije. */
final class KonkursSqlErrors {

    private static final int DUPLICATE_KEY = 1062;
    private static final int CHECK_VIOLATED = 3819;
    private static final int CHILD_ROW_REFERENCES = 1451;
    private static final int PARENT_ROW_MISSING = 1452;

    private KonkursSqlErrors() {
    }

    static SQLException applicationInsert(SQLException error) {
        String message = error.getMessage();
        if (error.getErrorCode() == DUPLICATE_KEY && message != null
                && message.endsWith("uq_prijava_student_konkurs'")) {
            throw new IllegalArgumentException("Za vaš JMBG već postoji prijava na ovaj konkurs. "
                    + "Ponovo učitajte listu konkursa.", error);
        }
        return error;
    }

    /** Baca IllegalArgumentException za poznate slučajeve; inače vraća izvornu grešku. */
    static SQLException translate(SQLException exception) {
        String message = exception.getMessage() == null ? "" : exception.getMessage();
        int code = exception.getErrorCode();

        if (code == DUPLICATE_KEY) {
            if (message.contains("uq_kategorije_naziv")) {
                throw new IllegalArgumentException("Kategorija s tim nazivom već postoji u ovom konkursu.");
            }
            if (message.contains("uq_kriteriji_opseg_naziv")) {
                throw new IllegalArgumentException("Kriterij s tim nazivom već postoji u istom opsegu.");
            }
            if (message.contains("uq_zahtjev_opseg")) {
                throw new IllegalArgumentException("Taj zahtjev za dokument već postoji za isti opseg.");
            }
            if (message.contains("uq_skale_pocetak")) {
                throw new IllegalArgumentException("Interval s tim početkom već postoji.");
            }
            throw new IllegalArgumentException("Zapis s tim podacima već postoji.");
        }
        if (code == CHILD_ROW_REFERENCES) {
            throw new IllegalArgumentException("Stavka se koristi u drugim podacima i ne može se obrisati.");
        }
        if (code == PARENT_ROW_MISSING) {
            throw new IllegalArgumentException("Odabrana veza ne postoji ili ne pripada ovom konkursu.");
        }
        if (code == CHECK_VIOLATED) {
            throw new IllegalArgumentException("Uneseni podaci nisu u dozvoljenim granicama.");
        }
        if ("45000".equals(exception.getSQLState()) && !message.isBlank()) {
            // Poruke iz okidača baze (SIGNAL) su pisane za korisnika.
            throw new IllegalArgumentException(message);
        }
        return exception;
    }
}
