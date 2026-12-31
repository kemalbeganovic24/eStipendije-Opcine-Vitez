package org.example.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
@EnabledIfEnvironmentVariable(named = "VES43_TEST_PORT", matches = "[0-9]+")
@EnabledIfEnvironmentVariable(named = "VES164_RESTORE_TEST", matches = "true")
class BackupRestoreIntegrationTest {
    @TempDir Path directory;

    @Test
    void exportedRowsAndGeneratedValuesSurviveRestoreIntoEmptySchema() throws Exception {
        try (var source = connect("estipendija_ves43_test");
             var restored = connect("estipendija_ves164_restore")) {
            source.setAutoCommit(false);
            restored.setAutoCommit(false);
            try {
                var tables = tables(source);
                assertEquals(tables, tables(restored));
                assertTrue(tables.containsAll(List.of("prijave", "dokumenti_prijave", "bodovi_prijave",
                        "ugovori", "isplate", "audit_log")));
                for (String table : tables) {
                    assertTrue(rows(restored, table).isEmpty(), "Odredište mora biti prazno: " + table);
                }

                // Cross the 200-row INSERT boundary with quotes, newlines and non-ASCII characters.
                try (var insert = source.prepareStatement(
                        "INSERT INTO audit_log(akcija, entitet, opis) VALUES ('OTHER','test',?)")) {
                    for (int i = 0; i < 201; i++) {
                        insert.setString(1, "Željko D'Amico;\nČlan \\" + i);
                        insert.addBatch();
                    }
                    insert.executeBatch();
                }
                Path archive = directory.resolve("test.sql.gz");
                DatabaseExport.write(source, archive);
                restoreData(restored, archive);

                for (String table : tables) {
                    var expected = rows(source, table);
                    var actual = rows(restored, table);
                    assertEquals(expected.size(), actual.size(), table);
                    assertTrue(expected.equals(actual), "Sadržaj tabele se razlikuje: " + table);
                }
                // The restored schema must enforce references again after loading the dump.
                try (var statement = restored.createStatement()) {
                    var invalid = assertThrows(SQLException.class, () -> statement.executeUpdate(
                            "UPDATE isplate SET ugovor_id=0 WHERE broj_rate=1"));
                    // MySQL reports the generic FK error when the user cannot see constraint details.
                    assertEquals("23000", invalid.getSQLState());
                    assertTrue(invalid.getErrorCode() == 1216 || invalid.getErrorCode() == 1452,
                            invalid::getMessage);
                }
            } finally {
                restored.rollback();
                source.rollback();
            }
        }
    }

    private static Connection connect(String database) throws SQLException {
        int port = Integer.parseInt(System.getenv("VES43_TEST_PORT"));
        return DriverManager.getConnection("jdbc:mysql://127.0.0.1:" + port + "/" + database
                        + "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
                "ves43_tester", System.getenv("VES43_TEST_PASSWORD"));
    }

    private static void restoreData(Connection target, Path archive) throws IOException, SQLException {
        try (var gzip = new GZIPInputStream(Files.newInputStream(archive));
             var statement = target.createStatement()) {
            // DatabaseExport escapes line breaks inside values. Only read this test's own archive.
            String sql = new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
            for (String command : sql.split(";\n")) {
                if (!command.isBlank()) statement.execute(command.strip());
            }
        }
    }

    private static List<String> tables(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT table_name FROM information_schema.tables
                     WHERE table_schema=DATABASE() AND table_type='BASE TABLE' ORDER BY table_name
                     """)) {
            var names = new ArrayList<String>();
            while (result.next()) names.add(result.getString(1));
            return names;
        }
    }

    // Include nulls and duplicate rows without relying on physical storage order.
    private static Map<List<String>, Integer> rows(Connection connection, String table) throws SQLException {
        var columns = new ArrayList<String>();
        try (var query = connection.prepareStatement("""
                SELECT column_name, data_type FROM information_schema.columns
                WHERE table_schema=DATABASE() AND table_name=? ORDER BY ordinal_position
                """)) {
            query.setString(1, table);
            try (var metadata = query.executeQuery()) {
                while (metadata.next()) {
                    String name = DatabaseExport.identifier(metadata.getString(1));
                    // MySQL serializes JSON decimals as 48.50 before export and 48.5 after parsing.
                    columns.add("json".equalsIgnoreCase(metadata.getString(2))
                            ? "CAST(CAST(" + name + " AS CHAR CHARACTER SET utf8mb4) AS JSON)" : name);
                }
            }
        }
        String select = "SELECT " + String.join(", ", columns) + " FROM " + DatabaseExport.identifier(table);
        try (var statement = connection.createStatement(); var result = statement.executeQuery(select)) {
            var counts = new HashMap<List<String>, Integer>();
            while (result.next()) {
                var row = new ArrayList<String>(columns.size());
                for (int i = 1; i <= columns.size(); i++) row.add(result.getString(i));
                counts.merge(row, 1, Integer::sum);
            }
            return counts;
        }
    }
}
