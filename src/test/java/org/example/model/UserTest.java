
package org.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    @Test
    void noviKorisnikImaIspravnePocetneVrijednosti() {
        User korisnik = new User();

        assertTrue(korisnik.isAktivan());
        assertEquals(0, korisnik.getNeuspjeliPokusaji());
    }

    @Test
    void getteriISetteriIspravnoRade() {
        User korisnik = new User();

        korisnik.setIme("Amar");
        korisnik.setPrezime("Testić");
        korisnik.setEmail("amar@example.com");

        assertEquals("Amar", korisnik.getIme());
        assertEquals("Testić", korisnik.getPrezime());
        assertEquals("amar@example.com", korisnik.getEmail());
    }
}
