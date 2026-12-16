package org.example.model;

import java.time.LocalDateTime;

/** Član komisije imenovan na konkurs (tabela clanovi_komisije_konkursa + podaci o korisniku). */
public record KomisijaClan(
        long korisnikId,
        String ime,
        String prezime,
        String korisnickoIme,
        boolean aktivan,
        LocalDateTime imenovanAt
) {
    public String fullName() {
        return ime + " " + prezime;
    }
}
