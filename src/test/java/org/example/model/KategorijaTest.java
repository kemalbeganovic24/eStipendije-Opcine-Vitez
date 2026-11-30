
package org.example.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class KategorijaTest {

    @Test
    void novaKategorijaJePodrazumijevanoAktivna() {
        Kategorija kategorija = new Kategorija();

        assertTrue(kategorija.isAktivna());
        assertNull(kategorija.getId());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        Kategorija kategorija = new Kategorija(
                1L,
                "Izvrsni studenti",
                "Stipendije za studente s visokim prosjekom",
                20L,
                new BigDecimal("8.50"),
                true
        );

        assertEquals(1L, kategorija.getKonkursId());
        assertEquals("Izvrsni studenti", kategorija.getNaziv());
        assertEquals(20L, kategorija.getKvotaStipendija());
        assertEquals(0, new BigDecimal("8.50")
                .compareTo(kategorija.getMinProsjek()));
    }

    @Test
    void setterMozePromijenitiMinimalniProsjek() {
        Kategorija kategorija = new Kategorija();

        kategorija.setMinProsjek(new BigDecimal("9.00"));

        assertEquals(0, new BigDecimal("9.00")
                .compareTo(kategorija.getMinProsjek()));
    }
}
