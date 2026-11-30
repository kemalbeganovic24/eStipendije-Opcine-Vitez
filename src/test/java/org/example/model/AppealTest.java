
package org.example.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AppealTest {

    @Test
    void novaZalbaImaStatusPodnesena() {
        Appeal zalba = new Appeal();

        assertNull(zalba.getId());
        assertEquals(StatusZalbe.PODNESENA, zalba.getStatus());
        assertNull(zalba.getRijesioKorisnikId());
        assertNull(zalba.getRijesenoAt());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        Appeal zalba = new Appeal(
                10L,
                2L,
                "Smatram da bodovanje moje prijave nije ispravno."
        );

        assertEquals(10L, zalba.getPrijavaId());
        assertEquals(2L, zalba.getRangListaId());
        assertEquals(
                "Smatram da bodovanje moje prijave nije ispravno.",
                zalba.getTekstZalbe()
        );
        assertEquals(StatusZalbe.PODNESENA, zalba.getStatus());
    }

    @Test
    void podaciORjesavanjuZalbeSeIspravnoPostavljaju() {
        Appeal zalba = new Appeal();

        LocalDateTime vrijemeRjesavanja =
                LocalDateTime.of(2026, 11, 30, 12, 0);

        zalba.setStatus(StatusZalbe.USVOJENA);
        zalba.setOdlukaObrazlozenje("Zalba je osnovana.");
        zalba.setRijesioKorisnikId(5L);
        zalba.setRijesenoAt(vrijemeRjesavanja);

        assertEquals(StatusZalbe.USVOJENA, zalba.getStatus());
        assertEquals("Zalba je osnovana.",
                zalba.getOdlukaObrazlozenje());
        assertEquals(5L, zalba.getRijesioKorisnikId());
        assertEquals(vrijemeRjesavanja, zalba.getRijesenoAt());
    }
}
