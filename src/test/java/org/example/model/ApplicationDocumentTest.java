
package org.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationDocumentTest {

    @Test
    void noviDokumentImaIspravnePocetneVrijednosti() {
        ApplicationDocument dokument = new ApplicationDocument();

        assertNull(dokument.getId());
        assertEquals(1, dokument.getRedniBroj());
        assertEquals(1, dokument.getVerzija());
        assertEquals(StatusDokumenta.NA_CEKANJU, dokument.getStatus());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        ApplicationDocument dokument = new ApplicationDocument(
                10L,
                3L,
                null,
                25L
        );

        assertEquals(10L, dokument.getPrijavaId());
        assertEquals(3L, dokument.getZahtjevDokumentaId());
        assertNull(dokument.getClanDomacinstvaId());
        assertEquals(25L, dokument.getPdfDatotekaId());
    }

    @Test
    void setteriIspravnoMijenjajuPodatke() {
        ApplicationDocument dokument = new ApplicationDocument();

        dokument.setVerzija(2);
        dokument.setStatus(StatusDokumenta.DOPUNA_TRAZENA);
        dokument.setNapomenaKomisije("Potrebna novija potvrda");

        assertEquals(2, dokument.getVerzija());
        assertEquals(StatusDokumenta.DOPUNA_TRAZENA, dokument.getStatus());
        assertEquals("Potrebna novija potvrda",
                dokument.getNapomenaKomisije());
    }
}
