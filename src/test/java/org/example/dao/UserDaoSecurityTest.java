
package org.example.dao;

import org.example.model.Role;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserDaoSecurityTest {

    @Test
    void sqlInjectionUKorisnickomImenuOstajeParametar()
            throws Exception {

        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet keys = mock(ResultSet.class);

        when(connection.prepareStatement(
                anyString(), eq(java.sql.Statement.RETURN_GENERATED_KEYS)))
                .thenReturn(statement);

        when(statement.getGeneratedKeys()).thenReturn(keys);
        when(keys.next()).thenReturn(true);
        when(keys.getLong(1)).thenReturn(10L);

        String unos = "' OR '1'='1";

        UserDao dao = new UserDao();

        long id = dao.insert(
                connection,
                "Test",
                "Korisnik",
                unos,
                "test@example.com",
                "testni-hash",
                Role.ADMIN        );

        assertEquals(10L, id);

        verify(statement).setString(4, unos);
        verify(statement).executeUpdate();

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);

        verify(connection).prepareStatement(
                sqlCaptor.capture(),
                eq(java.sql.Statement.RETURN_GENERATED_KEYS)
        );

        String sql = sqlCaptor.getValue();

        assertTrue(sql.contains("VALUES ((SELECT id FROM uloge WHERE sifra = ?), ?, ?, ?, ?, ?)"));
        assertFalse(sql.contains(unos));
    }
}
