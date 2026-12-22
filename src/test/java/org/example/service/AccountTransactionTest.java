
package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountTransactionTest {

    private final Connection connection = mock(Connection.class);

    @AfterEach
    void cleanup() {
        Session.clear();
    }

    private SessionUser login() {
        User user = new User();
        user.setId(1L);
        user.setKorisnickoIme("test.admin");
        user.setIme("Test");
        user.setPrezime("Admin");
        user.setEmail("test@example.com");
        user.setAktivan(true);

        Session.setCurrentUser(new AuthUser(user, Role.ADMIN));
        return Session.getCurrentUser();
    }

    @Test
    void successfulAuthorizedTransactionCommits() throws Exception {
        SessionUser actor = login();

        String result = AccountTransaction.execute(
                c -> "success",
                actor,
                () -> connection
        );

        assertEquals("success", result);
        verify(connection).setAutoCommit(false);
        verify(connection).commit();
        verify(connection, never()).rollback();
        verify(connection).close();
    }

    @Test
    void logoutDuringTransactionCausesRollback() throws Exception {
        SessionUser actor = login();

        assertThrows(SecurityException.class, () ->
                AccountTransaction.execute(c -> {
                    Session.clear();
                    return null;
                }, actor, () -> connection)
        );

        verify(connection, never()).commit();
        verify(connection).rollback();
        verify(connection).close();
    }

    @Test
    void sessionReplacementCausesRollback() throws Exception {
        SessionUser actor = login();

        assertThrows(SecurityException.class, () ->
                AccountTransaction.execute(c -> {
                    User other = new User();
                    other.setId(2L);
                    other.setKorisnickoIme("test.student");
                    other.setIme("Test");
                    other.setPrezime("Student");
                    other.setAktivan(true);

                    Session.setCurrentUser(
                            new AuthUser(other, Role.STUDENT)
                    );
                    return null;
                }, actor, () -> connection)
        );

        verify(connection, never()).commit();
        verify(connection).rollback();
    }

    @Test
    void publicTransactionDoesNotRequireSession() throws Exception {
        Session.clear();

        String result = AccountTransaction.execute(
                c -> "public-operation",
                null,
                () -> connection
        );

        assertEquals("public-operation", result);
        verify(connection).commit();
        verify(connection, never()).rollback();
    }

    @Test
    void sqlFailureCausesRollback() throws Exception {
        SessionUser actor = login();

        assertThrows(SQLException.class, () ->
                AccountTransaction.execute(c -> {
                    throw new SQLException("Test SQL failure");
                }, actor, () -> connection)
        );

        verify(connection, never()).commit();
        verify(connection).rollback();
        verify(connection).close();
    }

    @Test
    void closeFailureAfterCommitMustNotDiscardStoredFiles() throws Exception {
        doThrow(new SQLException("close")).when(connection).close();
        var results = new ArrayList<AccountTransaction.Outcome>();
        assertThrows(SQLException.class, () -> AccountTransaction.execute(
                c -> "ok", login(), () -> connection, results::add));
        assertEquals(List.of(AccountTransaction.Outcome.COMMITTED), results);
    }

    @Test
    void lostCommitResponseHasUnknownOutcome() throws Exception {
        doThrow(new SQLException("commit")).when(connection).commit();
        var results = new ArrayList<AccountTransaction.Outcome>();
        assertThrows(SQLException.class, () -> AccountTransaction.execute(
                c -> "ok", login(), () -> connection, results::add));
        assertEquals(List.of(AccountTransaction.Outcome.UNKNOWN), results);
    }

    @Test
    void rollbackFailureIsPreserved() throws Exception {
        SessionUser actor = login();
        var outcomes = new ArrayList<AccountTransaction.Outcome>();

        doThrow(new SQLException("Rollback failed"))
                .when(connection).rollback();

        SQLException error = assertThrows(SQLException.class, () ->
                AccountTransaction.execute(c -> {
                    throw new SQLException("Original failure");
                }, actor, () -> connection, outcomes::add)
        );

        assertEquals(List.of(AccountTransaction.Outcome.UNKNOWN), outcomes);
        assertEquals("Original failure", error.getMessage());
        assertEquals(1, error.getSuppressed().length);
        assertEquals(
                "Rollback failed",
                error.getSuppressed()[0].getMessage()
        );
    }
}
