package org.example.dao;

import org.example.model.StatusPrijave;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import static org.example.model.StatusPrijave.*;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the production DAO and prepared UPDATE against an isolated H2 database. */
class ApplicationStatusDaoTest {
    private final ApplicationDao dao = new ApplicationDao();

    @Test
    void completeLifecycleIncludesSupplementAndAppeal() throws SQLException {
        try (var connection = database()) {
            verifyPath(connection, DRAFT, PODNESENA, U_PROVJERI, DOPUNA_TRAZENA,
                    U_PROVJERI, PROVJERENA, BODOVANA, NA_RANG_LISTI, ZALBA,
                    NA_RANG_LISTI, ODOBRENA, KONACNA);
            assertFalse(dao.updateStatus(connection, 1, KONACNA, DRAFT));
            assertEquals(KONACNA, status(connection));
        }
    }

    @Test
    void rejectionAndWithdrawalAreSeparatePaths() throws SQLException {
        try (var connection = database()) {
            verifyPath(connection, DRAFT, PODNESENA, U_PROVJERI, PROVJERENA,
                    BODOVANA, NA_RANG_LISTI, ODBIJENA, KONACNA);
        }
        try (var connection = database()) {
            verifyPath(connection, DRAFT, PODNESENA, DOPUNA_TRAZENA, POVUCENA);
            assertFalse(dao.updateStatus(connection, 1, POVUCENA, PODNESENA));
            assertEquals(POVUCENA, status(connection));
        }
    }

    @Test
    void blocksSkippedStepsRepeatedUpdatesAndStaleState() throws SQLException {
        try (var connection = database()) {
            assertFalse(dao.updateStatus(connection, 1, DRAFT, KONACNA));
            assertFalse(dao.updateStatus(connection, 1, DRAFT, DRAFT));
            assertFalse(dao.updateStatus(connection, 1, null, PODNESENA));
            assertFalse(dao.updateStatus(connection, 1, DRAFT, null));
            assertFalse(dao.updateStatus(connection, 99, DRAFT, PODNESENA));
            assertEquals(DRAFT, status(connection));
            assertTrue(dao.updateStatus(connection, 1, DRAFT, PODNESENA));
            assertFalse(dao.updateStatus(connection, 1, DRAFT, PODNESENA));
            assertFalse(dao.updateStatus(connection, 1, PODNESENA, DRAFT));
            assertEquals(PODNESENA, status(connection));
        }
    }

    @Test
    void supportsCallerRollback() throws SQLException {
        try (var connection = database()) {
            connection.setAutoCommit(false);
            assertTrue(dao.updateStatus(connection, 1, DRAFT, PODNESENA));
            assertEquals(PODNESENA, status(connection));
            connection.rollback();
            assertEquals(DRAFT, status(connection));
        }
    }

    private void verifyPath(Connection connection, StatusPrijave... path) throws SQLException {
        assertEquals(path[0], status(connection));
        for (int i = 1; i < path.length; i++) {
            assertTrue(dao.updateStatus(connection, 1, path[i - 1], path[i]));
            assertEquals(path[i], status(connection));
        }
    }

    private static Connection database() throws SQLException {
        var connection = DriverManager.getConnection("jdbc:h2:mem:");
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE prijave (id BIGINT PRIMARY KEY, status VARCHAR(30) NOT NULL)");
            statement.executeUpdate("INSERT INTO prijave VALUES (1, 'DRAFT')");
        } catch (SQLException failure) {
            connection.close();
            throw failure;
        }
        return connection;
    }

    private static StatusPrijave status(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT status FROM prijave WHERE id = 1");
             var result = statement.executeQuery()) {
            assertTrue(result.next());
            return StatusPrijave.valueOf(result.getString(1));
        }
    }
}
