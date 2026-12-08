
package org.example.model;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SessionUserTest {

    private AuthUser createAuthUser() {
        User user = new User();
        user.setId(1L);
        user.setKorisnickoIme("test.user");
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("test@example.com");
        user.setLozinkaHash("demo-bcrypt-hash");
        user.setAktivan(true);

        return new AuthUser(user, Role.STUDENT);
    }

    @Test
    void createsSessionUserFromAuthenticatedUser() {
        SessionUser session = SessionUser.from(createAuthUser());

        assertEquals(1L, session.id());
        assertEquals("test.user", session.korisnickoIme());
        assertEquals("Test Korisnik", session.fullName());
        assertEquals("test@example.com", session.email());
        assertEquals(Role.STUDENT, session.role());
    }

    @Test
    void doesNotExposePasswordHash() {
        SessionUser session = SessionUser.from(createAuthUser());

        assertTrue(
                Arrays.stream(SessionUser.class.getRecordComponents())
                        .noneMatch(component ->
                                component.getName().toLowerCase().contains("lozinka")
                                        || component.getName().toLowerCase().contains("password")
                                        || component.getName().toLowerCase().contains("hash"))
        );
    }

    @Test
    void changingOriginalUserDoesNotChangeSessionUser() {
        AuthUser auth = createAuthUser();
        SessionUser session = SessionUser.from(auth);

        auth.user().setIme("Promijenjeno");
        auth.user().setUlogaId(1);
        auth.user().setLozinkaHash("drugi-hash");

        assertEquals("Test", session.ime());
        assertEquals(Role.STUDENT, session.role());
    }

    @Test
    void rejectsInvalidUserId() {
        assertThrows(IllegalArgumentException.class,
                () -> new SessionUser(
                        0L, "test", "Test", "Korisnik",
                        "test@example.com", Role.STUDENT
                ));
    }

    @Test
    void rejectsMissingRequiredData() {
        assertThrows(NullPointerException.class,
                () -> SessionUser.from(null));

        assertThrows(NullPointerException.class,
                () -> new SessionUser(
                        1L, "test", "Test", "Korisnik",
                        "test@example.com", null
                ));
    }
}
