
package org.example.service;

import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SessionServiceTest {

    private final UserDao userDao = mock(UserDao.class);
    private final Connection connection = mock(Connection.class);

    private final SessionService service =
            new SessionService(userDao, () -> connection);

    @AfterEach
    void cleanup() {
        Session.clear();
    }

    private AuthUser createUser(
            long id, Role role, boolean active
    ) {
        User user = new User();
        user.setId(id);
        user.setKorisnickoIme("test.user." + id);
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("test" + id + "@example.com");
        user.setAktivan(active);

        return new AuthUser(user, role);
    }

    @Test
    void activeUserKeepsSession() throws Exception {
        AuthUser auth = createUser(1L, Role.ADMIN, true);
        Session.setCurrentUser(auth);

        SessionUser expected = Session.getCurrentUser();

        when(userDao.findById(connection, 1L))
                .thenReturn(Optional.of(auth));

        SessionUser result = service.requireValidSession();

        assertSame(expected, result);
        assertTrue(Session.isCurrent(expected));
    }

    @Test
    void deactivatedUserLosesSession() throws Exception {
        Session.setCurrentUser(
                createUser(1L, Role.ADMIN, true)
        );

        when(userDao.findById(connection, 1L))
                .thenReturn(Optional.of(
                        createUser(1L, Role.ADMIN, false)
                ));

        assertThrows(SessionInvalidatedException.class,
                service::requireValidSession);
        assertNull(Session.getCurrentUser());
    }

    @Test
    void changedRoleInvalidatesSession() throws Exception {
        Session.setCurrentUser(
                createUser(1L, Role.ADMIN, true)
        );

        when(userDao.findById(connection, 1L))
                .thenReturn(Optional.of(
                        createUser(1L, Role.STUDENT, true)
                ));

        assertThrows(SessionInvalidatedException.class,
                service::requireValidSession);
        assertNull(Session.getCurrentUser());
    }

    @Test
    void databaseErrorDoesNotSilentlyApproveAccess()
            throws Exception {

        Session.setCurrentUser(
                createUser(1L, Role.ADMIN, true)
        );

        SessionUser expected = Session.getCurrentUser();

        when(userDao.findById(connection, 1L))
                .thenThrow(new SQLException("Test database error"));

        assertThrows(SQLException.class,
                service::requireValidSession);

        assertSame(expected, Session.getCurrentUser());
    }

    @Test
    void oldValidationCannotInvalidateNewSession()
            throws Exception {

        Session.setCurrentUser(
                createUser(1L, Role.ADMIN, true)
        );

        when(userDao.findById(connection, 1L))
                .thenAnswer(invocation -> {
                    Session.setCurrentUser(
                            createUser(2L, Role.STUDENT, true)
                    );
                    return Optional.of(
                            createUser(1L, Role.ADMIN, false)
                    );
                });

        assertThrows(SecurityException.class,
                service::requireValidSession);

        assertNotNull(Session.getCurrentUser());
        assertEquals(2L, Session.getCurrentUser().id());
        assertEquals(Role.STUDENT,
                Session.getCurrentUser().role());
    }
}
