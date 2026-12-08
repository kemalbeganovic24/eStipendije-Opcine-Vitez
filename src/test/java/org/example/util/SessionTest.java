
package org.example.util;

import org.example.model.AuthUser;
import org.example.model.SessionUser;
import org.example.model.Role;
import org.example.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.*;

class SessionTest {

    @AfterEach
    void cleanup() {
        Session.clear();
    }


    private AuthUser createUser(long id, Role role) {
        User user = new User();

        user.setId(id);
        user.setKorisnickoIme("test.user." + id);
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("test" + id + "@example.com");
        user.setAktivan(true);
        user.setUlogaId(role.ordinal() + 1);

        return new AuthUser(user, role);
    }


    @Test
    void sessionStartsEmpty() {
        Session.clear();

        assertNull(Session.getCurrentUser());
    }

    @Test
    void sessionStoresAuthenticatedUser() {
        AuthUser user = createUser(1L, Role.ADMIN);

        Session.setCurrentUser(user);

        SessionUser session = Session.getCurrentUser();

        assertNotNull(session);
        assertEquals(user.user().getId(), session.id());
        assertEquals(user.user().getKorisnickoIme(),
                session.korisnickoIme());
        assertEquals(Role.ADMIN, session.role());

        // Sesija zadržava isti objekat tokom jedne prijave.
        assertSame(session, Session.getCurrentUser());
    }

    @Test
    void logoutClearsSession() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));

        Session.clear();

        assertNull(Session.getCurrentUser());
    }

    @Test
    void newLoginReplacesPreviousSession() {
        AuthUser first = createUser(1L, Role.ADMIN);
        AuthUser second = createUser(2L, Role.STUDENT);

        Session.setCurrentUser(first);
        SessionUser firstSession = Session.getCurrentUser();

        Session.setCurrentUser(second);
        SessionUser secondSession = Session.getCurrentUser();

        assertNotNull(secondSession);
        assertEquals(2L, secondSession.id());
        assertEquals(Role.STUDENT, secondSession.role());

        // Nova prijava mora kreirati novi sesijski objekat.
        assertNotSame(firstSession, secondSession);
    }


    @Test
    void sameUserGetsNewSessionAfterLogout() {
        AuthUser user = createUser(1L, Role.ADMIN);

        Session.setCurrentUser(user);
        SessionUser firstSession = Session.getCurrentUser();

        Session.clear();

        assertNull(Session.getCurrentUser());

        Session.setCurrentUser(user);
        SessionUser secondSession = Session.getCurrentUser();

        assertNotNull(secondSession);
        assertEquals(firstSession.id(), secondSession.id());

        // Ponovna prijava istog korisnika mora kreirati novu sesiju.
        assertNotSame(firstSession, secondSession);
    }

    @Test
    void oldSessionIsNotCurrentAfterNewLogin() {
        AuthUser user = createUser(1L, Role.ADMIN);

        Session.setCurrentUser(user);
        SessionUser oldSession = Session.getCurrentUser();

        Session.clear();
        Session.setCurrentUser(user);

        SessionUser newSession = Session.getCurrentUser();

        assertNotSame(oldSession, newSession);
        assertFalse(Session.getCurrentUser() == oldSession);
        assertSame(newSession, Session.getCurrentUser());
    }

    @Test
    void currentSessionIsRecognized() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));

        SessionUser current = Session.getCurrentUser();

        assertTrue(Session.isCurrent(current));
    }

    @Test
    void clearedSessionIsNoLongerCurrent() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));

        SessionUser previous = Session.getCurrentUser();

        Session.clear();

        assertFalse(Session.isCurrent(previous));
        assertFalse(Session.isCurrent(null));
    }

    @Test
    void previousSessionIsRejectedAfterNewLogin() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.setCurrentUser(createUser(2L, Role.STUDENT));
        SessionUser current = Session.getCurrentUser();

        assertFalse(Session.isCurrent(previous));
        assertTrue(Session.isCurrent(current));
    }

    @Test
    void clearIfCurrentRemovesActiveSession() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser current = Session.getCurrentUser();

        assertTrue(Session.clearIfCurrent(current));
        assertNull(Session.getCurrentUser());
    }

    @Test
    void clearIfCurrentDoesNotRemoveNewSession() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser oldSession = Session.getCurrentUser();

        Session.setCurrentUser(createUser(2L, Role.STUDENT));
        SessionUser newSession = Session.getCurrentUser();

        assertFalse(Session.clearIfCurrent(oldSession));
        assertSame(newSession, Session.getCurrentUser());
    }

    @Test
    void clearIfCurrentRejectsNull() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser current = Session.getCurrentUser();

        assertFalse(Session.clearIfCurrent(null));
        assertSame(current, Session.getCurrentUser());
    }


}
