
package org.example.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationTest {

    @Test
    void novaPrijavaImaStatusDraft() {
        Application prijava = new Application();

        assertEquals(StatusPrijave.DRAFT, prijava.getStatus());
        assertNull(prijava.getId());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        Application prijava = new Application(5L, 1L, 2L);

        assertEquals(5L, prijava.getStudentId());
        assertEquals(1L, prijava.getKonkursId());
        assertEquals(2L, prijava.getKategorijaId());
        assertEquals(StatusPrijave.DRAFT, prijava.getStatus());
    }

    @Test
    void snapshotPodaciSeIspravnoCuvaju() {
        Application prijava = new Application();

        prijava.setFakultetSnapshot("Politehnicki fakultet");
        prijava.setCiklusStudijaSnapshot(CiklusStudija.I);
        prijava.setGodinaStudijaSnapshot(3);
        prijava.setProsjekOcjenaSnapshot(new BigDecimal("8.75"));

        assertEquals("Politehnicki fakultet",
                prijava.getFakultetSnapshot());

        assertEquals(CiklusStudija.I,
                prijava.getCiklusStudijaSnapshot());

        assertEquals(3, prijava.getGodinaStudijaSnapshot());

        assertEquals(0, new BigDecimal("8.75")
                .compareTo(prijava.getProsjekOcjenaSnapshot()));
    }

    @Test
    void sviStatusiPrijaveOdgovarajuBazi() {
        String[] statusi = {
                "DRAFT",
                "PODNESENA",
                "U_PROVJERI",
                "DOPUNA_TRAZENA",
                "PROVJERENA",
                "BODOVANA",
                "NA_RANG_LISTI",
                "ODOBRENA",
                "ODBIJENA",
                "ZALBA",
                "KONACNA",
                "POVUCENA"
        };

        assertEquals(12, StatusPrijave.values().length);

        for (String status : statusi) {
            StatusPrijave vrijednost = StatusPrijave.valueOf(status);
            assertEquals(status, vrijednost.name());
        }
    }

}
