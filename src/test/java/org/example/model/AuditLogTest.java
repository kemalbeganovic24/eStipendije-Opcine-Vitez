
package org.example.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AuditLogTest {

    @Test
    void noviAuditLogNemaDodijeljenId() {
        AuditLog zapis = new AuditLog();

        assertNull(zapis.getId());
        assertNull(zapis.getAkcija());
        assertNull(zapis.getVrijemeAkcije());
    }

    @Test
    void konstruktorIspravnoPostavljaPodatke() {
        AuditLog zapis = new AuditLog(
                5L,
                "KOMISIJA",
                AkcijaAuditLog.STATUS_CHANGE,
                "prijave",
                12L
        );

        assertEquals(5L, zapis.getKorisnikId());
        assertEquals("KOMISIJA", zapis.getUlogaSnapshot());
        assertEquals(AkcijaAuditLog.STATUS_CHANGE, zapis.getAkcija());
        assertEquals("prijave", zapis.getEntitet());
        assertEquals(12L, zapis.getEntitetId());
    }

    @Test
    void dodatniPodaciSeIspravnoPostavljaju() {
        AuditLog zapis = new AuditLog();

        LocalDateTime vrijeme =
                LocalDateTime.of(2026, 11, 30, 14, 0);

        zapis.setOpis("Promijenjen status prijave");
        zapis.setIpAdresa("192.0.2.10");
        zapis.setVrijemeAkcije(vrijeme);

        assertEquals("Promijenjen status prijave", zapis.getOpis());
        assertEquals("192.0.2.10", zapis.getIpAdresa());
        assertEquals(vrijeme, zapis.getVrijemeAkcije());
    }
}
