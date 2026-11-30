
package org.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UlogaTest {

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        Uloga uloga = new Uloga(
                "STUDENT",
                "Student",
                "Korisnik koji podnosi prijavu"
        );

        assertEquals("STUDENT", uloga.getSifra());
        assertEquals("Student", uloga.getNaziv());
        assertEquals("Korisnik koji podnosi prijavu", uloga.getOpis());
        assertNull(uloga.getId());
    }

    @Test
    void setteriIspravnoMijenjajuPodatke() {
        Uloga uloga = new Uloga();

        uloga.setId(3);
        uloga.setSifra("KOMISIJA");
        uloga.setNaziv("Clan komisije");

        assertEquals(3, uloga.getId());
        assertEquals("KOMISIJA", uloga.getSifra());
        assertEquals("Clan komisije", uloga.getNaziv());
    }
}
