
package org.example.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class KriterijTest {

    @Test
    void noviKriterijJePodrazumijevanoAktivan() {
        Kriterij kriterij = new Kriterij();

        assertTrue(kriterij.isAktivan());
        assertNull(kriterij.getId());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        Kriterij kriterij = new Kriterij(
                1L,
                null,
                "Prosjek ocjena",
                "Bodovanje na osnovu prosjeka",
                TipKriterija.FORMULA,
                "PROSJEK_OCJENA",
                new BigDecimal("2.50"),
                null,
                new BigDecimal("30.00"),
                true
        );

        assertEquals(1L, kriterij.getKonkursId());
        assertNull(kriterij.getKategorijaId());
        assertEquals("Prosjek ocjena", kriterij.getNaziv());
        assertEquals(TipKriterija.FORMULA, kriterij.getTipKriterija());

        assertEquals(0, new BigDecimal("2.50")
                .compareTo(kriterij.getKoeficijent()));
    }

    @Test
    void setterMozePromijenitiTipKriterija() {
        Kriterij kriterij = new Kriterij();

        kriterij.setTipKriterija(TipKriterija.DA_NE);

        assertEquals(TipKriterija.DA_NE, kriterij.getTipKriterija());
    }
}
