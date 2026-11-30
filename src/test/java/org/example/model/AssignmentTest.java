
package org.example.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AssignmentTest {

    @Test
    void novaDodjelaImaStatusDodijeljena() {
        Assignment dodjela = new Assignment();

        assertNull(dodjela.getId());
        assertEquals(StatusDodjele.DODIJELJENA, dodjela.getStatus());
        assertNull(dodjela.getZavrsenoAt());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        Assignment dodjela = new Assignment(10L, 5L, 1L);

        assertEquals(10L, dodjela.getPrijavaId());
        assertEquals(5L, dodjela.getKomisijaKorisnikId());
        assertEquals(1L, dodjela.getDodijelioKorisnikId());
        assertEquals(StatusDodjele.DODIJELJENA, dodjela.getStatus());
    }

    @Test
    void podaciOZavrsetkuDodjeleSeIspravnoPostavljaju() {
        Assignment dodjela = new Assignment(10L, 5L, 1L);

        LocalDateTime vrijemeZavrsetka =
                LocalDateTime.of(2026, 11, 30, 14, 0);

        dodjela.setStatus(StatusDodjele.ZAVRSENA);
        dodjela.setZavrsenoAt(vrijemeZavrsetka);

        assertEquals(StatusDodjele.ZAVRSENA, dodjela.getStatus());
        assertEquals(vrijemeZavrsetka, dodjela.getZavrsenoAt());
    }
}
