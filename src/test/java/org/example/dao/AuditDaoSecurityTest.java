
package org.example.dao;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Connection;
import java.sql.PreparedStatement;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AuditDaoSecurityTest {

    @Test
    void sqlInjectionUOpisuOstajeParametar() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);

        when(connection.prepareStatement(anyString()))
                .thenReturn(statement);

        String unos = "'; DROP TABLE korisnici; --";

        AuditDao dao = new AuditDao();
        dao.log(connection, 1L, "UPDATE", "korisnici", 5L, unos);

        verify(statement).setString(5, unos);
        verify(statement).executeUpdate();

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);

        verify(connection).prepareStatement(sqlCaptor.capture());

        String sql = sqlCaptor.getValue();

        assertTrue(sql.contains("VALUES (?, ?, ?, ?, ?)"));
        assertFalse(sql.contains(unos));
    }
}
