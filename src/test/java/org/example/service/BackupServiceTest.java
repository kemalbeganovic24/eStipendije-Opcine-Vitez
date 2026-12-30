package org.example.service;

import org.example.dao.BackupDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusBackupa;
import org.example.model.User;
import org.example.util.ConnectionProvider;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class BackupServiceTest {
    @TempDir Path directory;
    private Path target;
    private Connection keeper;
    private ConnectionProvider database;
    private SessionUser admin;

    // H2 nema MySQL funkciju UTC_TIMESTAMP(6).
    public static LocalDateTime utcTimestamp(int precision) {
        return LocalDateTime.of(2027, 1, 1, 12, 5);
    }

    @BeforeEach
    void setup() throws SQLException {
        target = directory.resolve("stipendije.sql.gz");
        String url = "jdbc:h2:mem:ves153_" + UUID.randomUUID() + ";MODE=MySQL";
        database = () -> DriverManager.getConnection(url);
        keeper = database.getConnection();
        admin = login(Role.ADMIN);
        try (var s = keeper.createStatement()) {
            s.execute("CREATE ALIAS UTC_TIMESTAMP FOR 'org.example.service.BackupServiceTest.utcTimestamp'");
            s.execute("CREATE TABLE korisnici (id BIGINT PRIMARY KEY, ime VARCHAR, prezime VARCHAR)");
            s.execute("INSERT INTO korisnici VALUES (7, 'Ana', 'Test')");
            s.execute("""
                    CREATE TABLE backup_evidencija (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY, pokrenuo_korisnik_id BIGINT REFERENCES korisnici(id),
                        status VARCHAR, naziv_fajla VARCHAR, velicina_bajta BIGINT, napomena VARCHAR(500),
                        pocetak_at TIMESTAMP DEFAULT TIMESTAMP '2027-01-01 12:00:00', zavrsetak_at TIMESTAMP
                    )
                    """);
            s.execute("""
                    CREATE TABLE isplate (
                        id INT PRIMARY KEY, opis VARCHAR, iznos DECIMAL(10,2), placeno BOOLEAN, prilog VARBINARY,
                        kreirano TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                        ukupno DECIMAL(10,2) GENERATED ALWAYS AS (iznos * 2)
                    )
                    """);
            s.execute("""
                    INSERT INTO isplate (id, opis, iznos, placeno, prilog, kreirano)
                    VALUES (1, 'Član O''Neil', 125.50, TRUE, X'00AF', '2025-12-01 12:00:00'),
                           (2, NULL, 0.00, FALSE, NULL, NULL)
                    """);
        }
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @Test
    void successfulBackupRecordsActualCompressedSizeAndReplacesOldFile() throws Exception {
        Files.writeString(target, "Stara kopija");
        var service = withReader(() -> {
            var started = onlyRecord();
            assertEquals(StatusBackupa.U_TOKU, started.status());
            assertNull(started.finishedAt());
            assertNull(started.sizeBytes());
            return exportReader();
        });

        long size = service.run(admin, target);

        assertTrue(size > 0);
        assertEquals(Files.size(target), size);
        var saved = onlyRecord();
        assertEquals(StatusBackupa.USPJESNO, saved.status());
        assertEquals("Ana Test", saved.user());
        assertEquals("stipendije.sql.gz", saved.fileName());
        assertEquals(size, saved.sizeBytes());
        assertNull(saved.note());
        assertTrue(saved.finishedAt().isAfter(saved.startedAt()));
        assertTrue(readArchive().contains("INSERT INTO `isplate`"));
        assertFiles(target);
    }

    @Test
    void archiveContainsUtf8SqlForWritableColumnsWithEscapedAndTypedValues() throws Exception {
        withReader(this::exportReader).run(admin, target);
        String sql = readArchive();
        assertTrue(sql.startsWith("-- eStipendija Vitez"));
        assertTrue(sql.contains("SET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;"));
        assertTrue(sql.contains("INSERT INTO `isplate` (`id`, `opis`, `iznos`, `placeno`, `prilog`, `kreirano`) VALUES\n"));
        assertFalse(sql.contains("`ukupno`"));
        assertTrue(sql.contains("(1, 'Član O\\'Neil', 125.50, 1, 0x00af, '2025-12-01 12:00:00')"));
        assertTrue(sql.contains("(2, NULL, 0.00, 0, NULL, NULL)"));
        assertTrue(sql.endsWith(";\n\nSET FOREIGN_KEY_CHECKS=1;\n"));
    }

    @Test
    void moreThanTwoHundredRowsAreSplitIntoCompleteInsertStatements() throws Exception {
        try (var s = keeper.createStatement()) {
            s.execute("INSERT INTO isplate (id, iznos) SELECT x, 1.00 FROM SYSTEM_RANGE(3, 201)");
        }
        withReader(this::exportReader).run(admin, target);
        String sql = readArchive();
        var inserts = sql.lines().filter(line -> line.startsWith("INSERT INTO `isplate`")).toList();
        assertEquals(2, inserts.size());
        var values = sql.lines().filter(line -> line.startsWith("(")).toList();
        assertEquals(201, values.size());
        assertTrue(values.get(199).endsWith(");"));
        assertTrue(values.get(200).endsWith(");"));
        assertEquals(201, values.stream().distinct().count());
    }

    @Test
    void failedExportKeepsPreviousArchiveByteForByteAndRecordsFailure() throws Exception {
        withReader(this::exportReader).run(admin, target);
        byte[] original = Files.readAllBytes(target);
        var previous = onlyRecord();
        var failure = new SQLException("Prekinuto čitanje tabele");
        var reader = mock(Connection.class);
        when(reader.prepareStatement(anyString())).thenThrow(failure);

        var error = assertThrows(IllegalStateException.class, () -> withReader(() -> reader).run(admin, target));

        assertSame(failure, error.getCause());
        assertArrayEquals(original, Files.readAllBytes(target));
        assertFiles(target);
        var history = new BackupService(database).history(admin);
        assertEquals(2, history.size());
        assertEquals(previous, history.getLast());
        assertFailure(history.getFirst(), failure.getMessage());
    }

    @Test
    void unavailableReaderPreservesExistingFileAndLimitsErrorNote() throws Exception {
        Files.writeString(target, "Postojeća kopija");
        var failure = new SQLException("Greška".repeat(100));
        var service = withReader(() -> { throw failure; });
        var error = assertThrows(IllegalStateException.class, () -> service.run(admin, target));
        assertSame(failure, error.getCause());
        assertEquals("Postojeća kopija", Files.readString(target));
        assertFailure(onlyRecord(), failure.getMessage().substring(0, 500));
        assertFiles(target);
    }

    @Test
    void failedSuccessUpdateDoesNotReplaceExistingFile() throws Exception {
        Files.writeString(target, "Prethodna kopija");
        try (var s = keeper.createStatement()) {
            s.execute("ALTER TABLE backup_evidencija ADD CONSTRAINT test_failure CHECK (status <> 'USPJESNO')");
        }
        var service = withReader(this::exportReader);
        var error = assertThrows(IllegalStateException.class, () -> service.run(admin, target));
        assertInstanceOf(SQLException.class, error.getCause());
        assertEquals("Prethodna kopija", Files.readString(target));
        assertEquals(StatusBackupa.NEUSPJESNO, onlyRecord().status());
        assertFiles(target);
    }

    @Test
    void directoryCannotBeReplacedByArchiveAndSuccessIsRolledBack() throws Exception {
        Files.createDirectory(target);
        var service = withReader(this::exportReader);
        assertThrows(IllegalStateException.class, () -> service.run(admin, target));
        assertTrue(Files.isDirectory(target));
        assertFiles(target);
        var saved = onlyRecord();
        assertEquals(StatusBackupa.NEUSPJESNO, saved.status());
        assertNull(saved.sizeBytes());
        assertNull(saved.fileName());
        assertFalse(saved.note().isBlank());
    }

    @Test
    void failureToRecordErrorDoesNotHideOriginalCause() throws Exception {
        var exportError = new SQLException("Greška izvoza");
        var loggingError = new SQLException("Evidencija nije dostupna");
        var connections = mock(ConnectionProvider.class);
        when(connections.getConnection()).thenAnswer(call -> database.getConnection())
                .thenThrow(exportError).thenThrow(loggingError);
        var service = new BackupService(connections);
        var error = assertThrows(IllegalStateException.class, () -> service.run(admin, target));
        assertSame(exportError, error.getCause());
        assertArrayEquals(new Throwable[]{loggingError}, exportError.getSuppressed());
        assertFiles();
    }

    @Test
    void runtimeErrorWithoutMessageLeavesNoPartialArchive() throws Exception {
        var reader = mock(Connection.class);
        var failure = new IllegalArgumentException();
        when(reader.prepareStatement(anyString())).thenThrow(failure);
        var error = assertThrows(IllegalStateException.class, () -> withReader(() -> reader).run(admin, target));
        assertSame(failure, error.getCause());
        assertFailure(onlyRecord(), "IllegalArgumentException");
        assertFiles();
    }

    @Test
    void missingDestinationDirectoryIsReportedAsIoFailure() throws Exception {
        var missing = directory.resolve("missing/backup.sql.gz");
        var error = assertThrows(IllegalStateException.class, () -> new BackupService(database).run(admin, missing));
        assertInstanceOf(IOException.class, error.getCause());
        assertFailure(onlyRecord(), error.getCause().getMessage());
        assertFiles();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"STUDENT", "KOMISIJA"})
    void nonAdminsCannotReadHistoryOrStartBackup(Role role) throws IOException {
        assertDenied(login(role));
    }

    @Test
    void loggedOutOrReplacedAdministratorCannotAccessBackups() throws IOException {
        Session.clear();
        assertDenied(null);
        assertDenied(admin);
        login(Role.ADMIN);
        assertDenied(admin);
    }

    private void assertDenied(SessionUser actor) throws IOException {
        var provider = mock(ConnectionProvider.class);
        var service = new BackupService(provider);
        assertThrows(SecurityException.class, () -> service.run(actor, target));
        assertThrows(SecurityException.class, () -> service.history(actor));
        verifyNoInteractions(provider);
        assertFiles();
    }

    private BackupService withReader(ConnectionProvider reader) throws SQLException {
        var connections = mock(ConnectionProvider.class);
        when(connections.getConnection())
                .thenAnswer(call -> database.getConnection())
                .thenAnswer(call -> reader.getConnection())
                .thenAnswer(call -> database.getConnection());
        return new BackupService(connections);
    }

    // Samo upiti za MySQL metapodatke su zamijenjeni. SELECT i čitanje vrijednosti izvršava H2.
    private Connection exportReader() throws SQLException {
        var reader = mock(Connection.class);
        when(reader.prepareStatement(contains("information_schema.tables")))
                .thenReturn(keeper.prepareStatement("SELECT 'isplate' AS naziv"));
        when(reader.prepareStatement(contains("information_schema.columns"))).thenReturn(keeper.prepareStatement("""
                SELECT LOWER(column_name) AS naziv,
                       CASE WHEN is_generated = 'ALWAYS' THEN 'STORED GENERATED'
                            WHEN column_default IS NOT NULL THEN 'DEFAULT_GENERATED'
                            ELSE '' END AS dodatno
                FROM information_schema.columns WHERE table_schema = 'PUBLIC' AND table_name = UPPER(?)
                ORDER BY ordinal_position
                """));
        when(reader.createStatement()).thenAnswer(call -> keeper.createStatement());
        return reader;
    }

    private BackupDao.Row onlyRecord() throws SQLException {
        var history = new BackupService(database).history(admin);
        assertEquals(1, history.size());
        return history.getFirst();
    }

    private static void assertFailure(BackupDao.Row row, String note) {
        assertEquals(StatusBackupa.NEUSPJESNO, row.status());
        assertEquals(note, row.note());
        assertNull(row.fileName());
        assertNull(row.sizeBytes());
        assertFalse(row.finishedAt().isBefore(row.startedAt()));
    }

    private String readArchive() throws IOException {
        try (var gzip = new GZIPInputStream(Files.newInputStream(target))) {
            return new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void assertFiles(Path... expected) throws IOException {
        try (var files = Files.list(directory)) {
            assertEquals(List.of(expected), files.toList());
        }
    }

    private static SessionUser login(Role role) {
        User user = new User();
        user.setId(7L);
        user.setIme("Ana");
        user.setPrezime("Test");
        user.setKorisnickoIme("ana");
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }
}
