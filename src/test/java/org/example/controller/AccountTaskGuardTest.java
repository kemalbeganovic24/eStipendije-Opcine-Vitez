
package org.example.controller;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.service.SessionService;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountTaskGuardTest {

    private final SessionService sessionService =
            mock(SessionService.class);

    private final AccountTaskGuard guard =
            new AccountTaskGuard(sessionService);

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

        return new AuthUser(user, role);
    }

    @Test
    void publicOperationDoesNotCheckDatabase() throws Exception {
        Session.clear();

        assertDoesNotThrow(() ->
                guard.requireAllowed(null, false));

        verifyNoInteractions(sessionService);
    }

    @Test
    void protectedOperationValidatesDatabaseSession()
            throws Exception {

        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser expected = Session.getCurrentUser();

        when(sessionService.requireValidSession())
                .thenReturn(expected);

        assertDoesNotThrow(() ->
                guard.requireAllowed(expected, true));

        verify(sessionService).requireValidSession();
    }

    @Test
    void protectedOperationWithoutSessionIsRejected()
            throws Exception {

        Session.clear();

        assertThrows(SecurityException.class, () ->
                guard.requireAllowed(null, true));

        verifyNoInteractions(sessionService);
    }

    @Test
    void mismatchedValidatedSessionIsRejected()
            throws Exception {

        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser expected = Session.getCurrentUser();

        SessionUser other = new SessionUser(
                2L,
                "other.user",
                "Other",
                "User",
                "other@example.com",
                Role.STUDENT
        );

        when(sessionService.requireValidSession())
                .thenReturn(other);

        assertThrows(SecurityException.class, () ->
                guard.requireAllowed(expected, true));
    }

    @Test
    void databaseFailureBlocksProtectedOperation()
            throws Exception {

        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser expected = Session.getCurrentUser();

        when(sessionService.requireValidSession())
                .thenThrow(new SQLException("Database unavailable"));

        assertThrows(SQLException.class, () ->
                guard.requireAllowed(expected, true));
    }

    @Test
    void logoutDuringValidationIsRejected()
            throws Exception {

        Session.setCurrentUser(createUser(1L, Role.ADMIN));
        SessionUser expected = Session.getCurrentUser();

        when(sessionService.requireValidSession())
                .thenAnswer(invocation -> {
                    Session.clear();
                    return expected;
                });

        assertThrows(SecurityException.class, () ->
                guard.requireAllowed(expected, true));
    }
}
