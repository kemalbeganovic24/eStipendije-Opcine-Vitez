
package org.example.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class UgovorTest {

    @Test
    void noviUgovorImaStatusNacrt() {
        Ugovor ugovor = new Ugovor();

        assertNull(ugovor.getId());
        assertEquals(StatusUgovora.NACRT, ugovor.getStatus());
        assertNull(ugovor.getDatumPotpisivanja());
        assertNull(ugovor.getUkupniIznos());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        LocalDate datum = LocalDate.of(2026, 11, 30);

        Ugovor ugovor = new Ugovor(
                10L,
                3L,
                2L,
                "UG-2026-001",
                "1234567890123456",
                "Testna banka",
                datum,
                new BigDecimal("200.00"),
                10,
                1L
        );

        assertEquals(10L, ugovor.getPrijavaId());
        assertEquals(3L, ugovor.getRangStavkaId());
        assertEquals(2L, ugovor.getSablonId());
        assertEquals("UG-2026-001", ugovor.getBrojUgovora());
        assertEquals(datum, ugovor.getDatumUgovora());

        assertEquals(0, new BigDecimal("200.00")
                .compareTo(ugovor.getMjesecniIznos()));

        assertEquals(10, ugovor.getBrojRata());
        assertNull(ugovor.getUkupniIznos());
        assertEquals(StatusUgovora.NACRT, ugovor.getStatus());
    }

    @Test
    void datumPotpisivanjaIStatusSeMoguPostaviti() {
        Ugovor ugovor = new Ugovor();

        LocalDate datumPotpisivanja = LocalDate.of(2026, 12, 1);

        ugovor.setDatumPotpisivanja(datumPotpisivanja);
        ugovor.setStatus(StatusUgovora.POTPISAN);

        assertEquals(datumPotpisivanja, ugovor.getDatumPotpisivanja());
        assertEquals(StatusUgovora.POTPISAN, ugovor.getStatus());
    }
}
