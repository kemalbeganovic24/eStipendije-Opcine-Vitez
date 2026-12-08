
package org.example.controller;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.service.SessionInvalidatedException;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AccountTaskAccessTest {

    private AuthUser createUser(long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setKorisnickoIme("test.user." + id);
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("test" + id + "@example.com");
        user.setAktivan(true);

        return new AuthUser(user, role);
    }

    @AfterEach
    void cleanup() {
        Session.clear();
    }

    @Test
    void publicOperationAllowedWithoutSession() {
        Session.clear();

        assertDoesNotThrow(() ->
                AccountTaskAccess.requireAllowed(null, false));
    }

    @Test
    void publicOperationRejectedWhenUserIsLoggedIn() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));

        assertThrows(SecurityException.class, () ->
                AccountTaskAccess.requireAllowed(null, false));
    }

    @Test
    void protectedOperationAllowedWithCurrentSession() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser current = Session.getCurrentUser();

        assertDoesNotThrow(() ->
                AccountTaskAccess.requireAllowed(current, true));
    }

    @Test
    void protectedOperationRejectedWithoutSession() {
        Session.clear();

        assertThrows(SecurityException.class, () ->
                AccountTaskAccess.requireAllowed(null, true));
    }

    @Test
    void protectedOperationRejectedAfterLogout() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.clear();

        assertThrows(SecurityException.class, () ->
                AccountTaskAccess.requireAllowed(previous, true));
    }

    @Test
    void protectedOperationRejectedAfterSessionReplacement() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.setCurrentUser(createUser(2L, Role.STUDENT));

        assertThrows(SecurityException.class, () ->
                AccountTaskAccess.requireAllowed(previous, true));
    }

    @Test
    void invalidatedSessionReturnsToLogin() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.clear();

        assertTrue(AccountTaskAccess.shouldReturnToLogin(
                true,
                previous,
                new SessionInvalidatedException()
        ));
    }

    @Test
    void ordinaryLogoutDoesNotTriggerRedirect() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.clear();

        assertFalse(AccountTaskAccess.shouldReturnToLogin(
                true,
                previous,
                new SecurityException("Sesija više nije aktivna.")
        ));
    }

    @Test
    void newLoginIsNotAffectedByOldInvalidation() {
        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.setCurrentUser(createUser(2L, Role.STUDENT));

        assertFalse(AccountTaskAccess.shouldReturnToLogin(
                true,
                previous,
                new SessionInvalidatedException()
        ));
    }

    @Test
    void publicOperationDoesNotTriggerRedirect() {
        Session.clear();

        assertFalse(AccountTaskAccess.shouldReturnToLogin(
                false,
                null,
                new SessionInvalidatedException()
        ));
    }

}
