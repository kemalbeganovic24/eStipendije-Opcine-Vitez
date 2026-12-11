package org.example.dao;

import org.example.model.StatusPrijave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JdbcQueriesTest {
    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet rows = mock(ResultSet.class);

    @Test
    void findOneReturnsEmptyWithoutCallingMapperWhenNoRowMatches() throws SQLException {
        String sql = "SELECT id FROM prijave WHERE id = ?";
        when(connection.prepareStatement(sql)).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(rows);
        JdbcQueries.RowMapper<?> mapper = mock(JdbcQueries.RowMapper.class);

        assertTrue(JdbcQueries.findOne(connection, sql, mapper, 19L).isEmpty());

        verifyNoInteractions(mapper);
        verify(statement).setObject(1, 19L);
        verify(rows).close();
        verify(statement).close();
        verify(connection, never()).close();
    }

    @Test
    void findAllMapsEveryRowInResultOrder() throws SQLException {
        String sql = "SELECT id FROM prijave WHERE student_id = ? ORDER BY id";
        when(connection.prepareStatement(sql)).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(rows);
        when(rows.next()).thenReturn(true, true, false);
        when(rows.getLong("id")).thenReturn(19L, 23L);

        assertEquals(List.of(19L, 23L), JdbcQueries.findAll(connection, sql, row -> row.getLong("id"), 8L));

        verify(statement).setObject(1, 8L);
        verify(rows).close();
        verify(statement).close();
    }

    @Test
    void findOneClosesJdbcResourcesAndPropagatesMappingError() throws SQLException {
        String sql = "SELECT id FROM prijave";
        SQLException failure = new SQLException("Neuspjelo čitanje rezultata");
        when(connection.prepareStatement(sql)).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(rows);
        when(rows.next()).thenReturn(true);
        when(rows.getLong("id")).thenThrow(failure);

        assertSame(failure, assertThrows(SQLException.class,
                () -> JdbcQueries.findOne(connection, sql, row -> row.getLong("id"))));

        InOrder closeOrder = inOrder(rows, statement);
        closeOrder.verify(rows).close();
        closeOrder.verify(statement).close();
        verify(connection, never()).close();
    }

    @Test
    void insertBindsEnumNameAndNullAndReturnsGeneratedId() throws SQLException {
        String sql = "INSERT INTO prijave (student_id, status, napomena) VALUES (?, ?, ?)";
        when(connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)).thenReturn(statement);
        when(statement.executeUpdate()).thenReturn(1);
        when(statement.getGeneratedKeys()).thenReturn(rows);
        when(rows.next()).thenReturn(true);
        when(rows.getLong(1)).thenReturn(19L);

        assertEquals(19L, JdbcQueries.insert(connection, sql, 8L, StatusPrijave.DRAFT, null));

        InOrder calls = inOrder(statement, rows);
        calls.verify(statement).setObject(1, 8L);
        calls.verify(statement).setObject(2, "DRAFT");
        calls.verify(statement).setObject(3, null);
        calls.verify(statement).executeUpdate();
        calls.verify(statement).getGeneratedKeys();
        calls.verify(rows).close();
        calls.verify(statement).close();
    }

    @Test
    void insertThrowsAndClosesResourcesWhenGeneratedIdIsMissing() throws SQLException {
        String sql = "INSERT INTO prijave (student_id) VALUES (?)";
        when(connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)).thenReturn(statement);
        when(statement.executeUpdate()).thenReturn(1);
        when(statement.getGeneratedKeys()).thenReturn(rows);
        when(rows.next()).thenReturn(false);

        assertThrows(SQLException.class, () -> JdbcQueries.insert(connection, sql, 8L));

        verify(rows, never()).getLong(1);
        verify(rows).close();
        verify(statement).close();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void modifyReturnsTrueOnlyWhenExactlyOneRowChanges(int affectedRows) throws SQLException {
        String sql = "DELETE FROM prijave WHERE id = ?";
        when(connection.prepareStatement(sql)).thenReturn(statement);
        when(statement.executeUpdate()).thenReturn(affectedRows);

        assertEquals(affectedRows == 1, JdbcQueries.modify(connection, sql, 19L));

        verify(statement).setObject(1, 19L);
        verify(statement).close();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "' OR '1'='1",
            "'; DROP TABLE korisnici; --",
            "admin' --",
            "test\\' OR 1=1 --"
    })
    void suspiciousInputIsBoundAsParameter(String input)
            throws SQLException {

        String sql =
                "SELECT id FROM korisnici WHERE korisnicko_ime = ?";

        when(connection.prepareStatement(sql))
                .thenReturn(statement);

        when(statement.executeQuery())
                .thenReturn(rows);

        JdbcQueries.findOne(
                connection,
                sql,
                row -> row.getLong("id"),
                input
        );

        verify(connection).prepareStatement(sql);
        verify(statement).setObject(1, input);
        verify(statement).executeQuery();

        verify(rows).close();
        verify(statement).close();
    }

}
