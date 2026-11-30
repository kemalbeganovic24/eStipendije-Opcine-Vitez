
package org.example.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class ScoreItemTest {

    @Test
    void noviScoreItemImaIspravnePocetneVrijednosti() {
        ScoreItem bodovi = new ScoreItem();

        assertNull(bodovi.getId());
        assertEquals(0, BigDecimal.ZERO.compareTo(
                bodovi.getAutomatskiBodovi()));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                bodovi.getKonacniBodovi()));
        assertFalse(bodovi.isJeRucnoKorigovano());
    }

    @Test
    void konstruktorPostavljaAutomatskeIKonacneBodove() {
        ScoreItem bodovi = new ScoreItem(
                10L,
                3L,
                new BigDecimal("8.75"),
                new BigDecimal("25.00")
        );

        assertEquals(10L, bodovi.getPrijavaId());
        assertEquals(3L, bodovi.getKriterijId());

        assertEquals(0, new BigDecimal("25.00").compareTo(
                bodovi.getAutomatskiBodovi()));

        assertEquals(0, bodovi.getAutomatskiBodovi().compareTo(
                bodovi.getKonacniBodovi()));
    }

    @Test
    void podaciORucnojKorekcijiSeIspravnoPostavljaju() {
        ScoreItem bodovi = new ScoreItem();

        bodovi.setJeRucnoKorigovano(true);
        bodovi.setKorigovaniBodovi(new BigDecimal("28.00"));
        bodovi.setKonacniBodovi(new BigDecimal("28.00"));
        bodovi.setObrazlozenjeKorekcije("Ispravljen prosjek ocjena");
        bodovi.setKorigovaoKorisnikId(5L);

        assertTrue(bodovi.isJeRucnoKorigovano());

        assertEquals(0, new BigDecimal("28.00").compareTo(
                bodovi.getKorigovaniBodovi()));

        assertEquals(0, new BigDecimal("28.00").compareTo(
                bodovi.getKonacniBodovi()));

        assertEquals("Ispravljen prosjek ocjena",
                bodovi.getObrazlozenjeKorekcije());

        assertEquals(5L, bodovi.getKorigovaoKorisnikId());
    }

    @Test
    void bezRucneKorekcijeKonacniBodoviOdgovarajuAutomatskim() {
        ScoreItem bodovi = new ScoreItem(
                10L,
                3L,
                new BigDecimal("8.75"),
                new BigDecimal("25.00")
        );

        assertFalse(bodovi.isJeRucnoKorigovano());
        assertNull(bodovi.getKorigovaniBodovi());

        assertEquals(0, bodovi.getAutomatskiBodovi()
                .compareTo(bodovi.getKonacniBodovi()));
    }

}
