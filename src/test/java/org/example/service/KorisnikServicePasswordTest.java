
package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.PasswordUtil;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KorisnikServicePasswordTest {

    private static final String CURRENT = "Ves32-Test-Current!2026";
    private static final String NEW_PASSWORD = "Ves32-Test-New!2026";
    private final UserDao users = mock(UserDao.class);
    private final AuditDao audit = mock(AuditDao.class);
    private final Connection connection = mock(Connection.class);

    private final KorisnikService service =
            new KorisnikService(users, audit, () -> connection);

    private String currentHash;

    @BeforeEach
    void setup() throws SQLException {
        User user = new User();
        user.setId(1L);
        user.setKorisnickoIme("test.admin");
        user.setIme("Test");
        user.setPrezime("Admin");
        user.setEmail("test@example.invalid");
        user.setAktivan(true);

        Session.setCurrentUser(new AuthUser(user, Role.ADMIN));

        currentHash = PasswordUtil.hash(CURRENT);

        when(users.lockActiveAccount(connection, 1L, Role.ADMIN))
                .thenReturn(Optional.of(currentHash));
    }

    @AfterEach
    void cleanup() {
        Session.clear();
    }

    @Test
    void successfulPasswordChangeCommitsAndAudits() throws Exception {
        when(users.updatePassword(eq(connection), eq(1L), anyString()))
                .thenReturn(true);

        service.changeOwnPassword(CURRENT, NEW_PASSWORD);

        assertNotNull(Session.getCurrentUser());
        assertEquals(1L, Session.getCurrentUser().id());

        verify(users).updatePassword(
                eq(connection),
                eq(1L),
                argThat(hash -> PasswordUtil.verify(NEW_PASSWORD, hash))
        );

        verify(audit).log(
                eq(connection),
                eq(1L),
                eq("UPDATE"),
                eq("korisnici"),
                eq(1L),
                anyString()
        );

        verify(connection).commit();
        verify(connection, never()).rollback();
    }

    @Test
    void incorrectCurrentPasswordIsRejected() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> service.changeOwnPassword(
                        "Pogresna123!", NEW_PASSWORD));

        assertNotNull(Session.getCurrentUser());
        assertEquals(1L, Session.getCurrentUser().id());

        verify(users, never()).updatePassword(
                any(), anyLong(), anyString());

        verifyNoInteractions(audit);
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void samePasswordCannotBeReused() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> service.changeOwnPassword(CURRENT, CURRENT));

        verify(users, never()).updatePassword(
                any(), anyLong(), anyString());

        verifyNoInteractions(audit);
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void unsuccessfulUpdateDoesNotCreateAudit() throws Exception {
        when(users.updatePassword(
                eq(connection), eq(1L), anyString()
        )).thenReturn(false);

        assertThrows(SecurityException.class,
                () -> service.changeOwnPassword(
                        CURRENT, NEW_PASSWORD));

        assertNotNull(Session.getCurrentUser());
        assertEquals(1L, Session.getCurrentUser().id());

        verifyNoInteractions(audit);
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    void auditFailureCausesRollback() throws Exception {
        when(users.updatePassword(
                eq(connection), eq(1L), anyString()
        )).thenReturn(true);

        doThrow(new SQLException("Audit unavailable"))
                .when(audit).log(
                        eq(connection),
                        eq(1L),
                        eq("UPDATE"),
                        eq("korisnici"),
                        eq(1L),
                        anyString()
                );

        assertThrows(SQLException.class,
                () -> service.changeOwnPassword(
                        CURRENT, NEW_PASSWORD));

        verify(connection).rollback();
        verify(connection, never()).commit();
    }
}
