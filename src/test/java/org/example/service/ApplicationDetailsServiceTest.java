
package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.util.Session;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ApplicationDetailsServiceTest {

    private final ApplicationDetailsService service =
            new ApplicationDetailsService();

    private SessionUser login(Role role) {
        User user = new User();

        user.setId(1L);
        user.setKorisnickoIme("ves49.test");
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("ves49@example.com");

        Session.setCurrentUser(new AuthUser(user, role));

        return Session.getCurrentUser();
    }

    @AfterEach
    void cleanup() {
        Session.clear();
    }

    @Test
    void neprijavljenKorisnikNemaPristup() {
        assertThrows(NullPointerException.class, () ->
                service.getDetails(null, 1L)
        );
    }

    @Test
    void studentNeMozePregledatiDetalje() {
        SessionUser student = login(Role.STUDENT);

        assertThrows(SecurityException.class, () ->
                service.getDetails(student, 1L)
        );
    }

    @Test
    void clanKomisijeNemaAdministratorskiPristup() {
        SessionUser komisija = login(Role.KOMISIJA);

        assertThrows(SecurityException.class, () ->
                service.getDetails(komisija, 1L)
        );
    }

    @Test
    void odjavljenaSesijaNemaPristup() {
        SessionUser admin = login(Role.ADMIN);

        Session.clear();

        assertThrows(SecurityException.class, () ->
                service.getDetails(admin, 1L)
        );
    }

    @Test
    void negativanIdPrijaveSeOdbija() {
        SessionUser admin = login(Role.ADMIN);

        assertThrows(IllegalArgumentException.class, () ->
                service.getDetails(admin, -1L)
        );
    }

    @Test
    void nultiIdPrijaveSeOdbija() {
        SessionUser admin = login(Role.ADMIN);

        assertThrows(IllegalArgumentException.class, () ->
                service.getDetails(admin, 0L)
        );
    }
}
