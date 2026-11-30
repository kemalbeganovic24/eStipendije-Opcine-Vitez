package org.example.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestPasswordUtilTest {

    /** Isti hash kao @bcrypt_demo u db/seed.sql (demo lozinka Test123!Demo). */
    private static final String SEED_HASH = "$2a$10$UGFEfGdfutSKC5ZD5m9r0.s6awSNygIEwq3TkCfNvDpQJm8TTjjOq";

    @Test
    void hashNijeOtvoreniTekst() {
        assertNotEquals("tajna123", PasswordUtil.hash("tajna123"));
    }

    @Test
    void tacnaLozinkaSeVerifikuje() {
        assertTrue(PasswordUtil.verify("tajna123", PasswordUtil.hash("tajna123")));
    }

    @Test
    void pogresnaLozinkaPada() {
        assertFalse(PasswordUtil.verify("pogresna", PasswordUtil.hash("tajna123")));
    }

    @Test
    void istaLozinkaDajeRazliciteHasheve() {
        assertNotEquals(PasswordUtil.hash("tajna123"), PasswordUtil.hash("tajna123"));
    }

    @Test
    void demoHashIzSeedaOdgovaraDemoLozinci() {
        assertTrue(PasswordUtil.verify("Test123!Demo", SEED_HASH));
        assertFalse(PasswordUtil.verify("test123!demo", SEED_HASH));
    }

    @Test
    void praznoIliNullNikadaNeProlazi() {
        assertFalse(PasswordUtil.verify(null, SEED_HASH));
        assertFalse(PasswordUtil.verify("Test123!Demo", null));
        assertFalse(PasswordUtil.verify("Test123!Demo", ""));
    }
}
