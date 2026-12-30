
package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ApplicationListServiceTest {

    private final ApplicationListService service =
            new ApplicationListService();

    private SessionUser login(Role role) {
        User user = new User();
        user.setId(1L);
        user.setKorisnickoIme("test.user");
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("test@example.com");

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
                service.findFiltered(null, null, null, "")
        );
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void importRequiresCurrentAdminBeforeReadingAnyFileOrOpeningConnection(Role role) {
        var imports = new ApplicationImportService(() -> {
            throw new AssertionError("Nedozvoljen pristup bazi");
        });
        var actor = login(role);
        if (role == Role.ADMIN) Session.clear();
        assertThrows(SecurityException.class, () -> imports.targets(actor));
        assertThrows(SecurityException.class, () -> imports.preview(actor, null, null));
        assertThrows(SecurityException.class, () -> imports.save(actor, null));
    }

    @Test
    void studentNeMozePregledatiSvePrijave() {
        SessionUser student = login(Role.STUDENT);

        assertThrows(SecurityException.class, () ->
                service.findFiltered(student, null, null, "")
        );
    }

    @Test
    void clanKomisijeNemaAdminPristup() {
        SessionUser komisija = login(Role.KOMISIJA);

        assertThrows(SecurityException.class, () ->
                service.findFiltered(komisija, null, null, "")
        );
    }

    @Test
    void odjavljenaSesijaNemaPristup() {
        SessionUser admin = login(Role.ADMIN);
        Session.clear();

        assertThrows(SecurityException.class, () ->
                service.findFiltered(admin, null, null, "")
        );
    }

    @Test
    void neispravanIdKonkursaSeOdbija() {
        SessionUser admin = login(Role.ADMIN);

        assertThrows(IllegalArgumentException.class, () ->
                service.findFiltered(admin, -1L, null, "")
        );
    }
}
