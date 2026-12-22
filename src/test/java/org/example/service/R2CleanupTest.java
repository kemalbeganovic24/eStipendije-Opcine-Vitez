package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.dao.AuditDao;
import org.example.dao.DocumentDao;
import org.example.model.DraftDocument.Slot;
import org.example.util.ConnectionProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.example.service.AccountTransaction.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class R2CleanupTest {
    private final String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL";
    private final ConnectionProvider connections = () -> DriverManager.getConnection(url);
    private final DocumentDao documents = new DocumentDao();
    private final R2Cleanup cleanup = new R2Cleanup(connections, documents, new AuditDao(connections), 5L);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final String key = "r2/prijava-7/" + UUID.randomUUID() + ".pdf";
    private Connection db;
    @TempDir Path directory;

    @BeforeEach
    void prepare() throws SQLException {
        db = connections.getConnection();
        try (var sql = db.createStatement()) {
            sql.execute("CREATE TABLE prijave(id BIGINT PRIMARY KEY, status VARCHAR)");
            sql.execute("INSERT INTO prijave VALUES (7, 'DRAFT')");
            sql.execute("CREATE TABLE pdf_datoteke(id BIGINT PRIMARY KEY, storage_kljuc VARCHAR UNIQUE, postavio_korisnik_id BIGINT)");
            sql.execute("""
                    CREATE TABLE dokumenti_prijave(prijava_id BIGINT, zahtjev_dokumenta_id BIGINT,
                    subjekt_kljuc BIGINT, redni_broj INT, status VARCHAR, pdf_datoteka_id BIGINT REFERENCES pdf_datoteke)
                    """);
            sql.execute("CREATE TABLE zalbe(prilog_pdf_id BIGINT REFERENCES pdf_datoteke)");
            sql.execute("CREATE TABLE ugovori(pdf_datoteka_id BIGINT REFERENCES pdf_datoteke)");
            sql.execute("CREATE TABLE backup_evidencija(id BIGINT PRIMARY KEY, storage_kljuc VARCHAR)");
            sql.execute("CREATE TABLE audit_log(korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR, entitet_id BIGINT, opis VARCHAR)");
        }
    }

    @AfterEach
    void close() throws SQLException {
        db.close();
    }

    @Test
    void removesOnlyUnreferencedVersionsAfterCommit() throws Exception {
        try (var sql = db.createStatement(); var insert = db.prepareStatement("""
                INSERT INTO pdf_datoteke VALUES (1, ?, 5), (2, 'appeal', 5), (3, 'contract', 5), (4, 'backup', 5)
                """)) {
            insert.setString(1, key);
            insert.executeUpdate();
            sql.execute("INSERT INTO dokumenti_prijave SELECT 7, 9, 0, 1, 'NA_CEKANJU', id FROM pdf_datoteke");
            sql.execute("INSERT INTO zalbe VALUES (2)");
            sql.execute("INSERT INTO ugovori VALUES (3)");
            sql.execute("INSERT INTO backup_evidencija VALUES (1, 'backup')");
        }
        doAnswer(call -> {
            assertEquals(0, count("SELECT COUNT(*) FROM pdf_datoteke WHERE id=1"));
            assertEquals(1, count("SELECT COUNT(*) FROM audit_log WHERE akcija='OTHER' AND entitet_id=1"));
            return null;
        }).when(storage).delete(key);
        try (var files = new DraftFiles(directory, () -> storage)) {
            AccountTransaction.execute(c -> {
                var removed = documents.removeDraftDocument(c, 7, new Slot(9, null), 5);
                assertEquals(4, removed.size());
                for (var file : removed) {
                    if (file.pdfDeleted()) {
                        files.removeAfterCommit(7, file.key(), file.pdfId());
                    }
                }
                verifyNoInteractions(storage);
                return null;
            }, null, connections, outcome -> files.finish(outcome, cleanup));
            verify(storage).delete(key);
            verifyNoMoreInteractions(storage);
        }
        assertEquals(0, count("SELECT COUNT(*) FROM dokumenti_prijave"));
        assertEquals(3, count("SELECT COUNT(*) FROM pdf_datoteke WHERE id IN (2,3,4)"));
        assertEquals(1, count("SELECT COUNT(*) FROM audit_log WHERE korisnik_id=5 AND akcija='DELETE' AND entitet_id=1"));
    }

    @Test
    void confirmedUploadAndRolledBackRemovalKeepTheirObjects() throws Exception {
        var source = directory.resolve("saved.pdf");
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(source.toFile());
        }
        try (var files = new DraftFiles(directory, () -> storage)) {
            var saved = files.store(7, source, 10000);
            files.finish(COMMITTED, cleanup);
            try (var removal = new DraftFiles(directory, () -> storage)) {
                removal.removeAfterCommit(7, saved.key(), 1);
                removal.finish(ROLLED_BACK, cleanup);
            }
            verify(storage, never()).delete(anyString());
        }
        assertEquals(0, count("SELECT COUNT(*) FROM audit_log"));
    }

    @Test
    void failedInsertCleansAllNewUploadsOnlyAndPreservesOriginalError() throws Exception {
        var source = directory.resolve("test.pdf");
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(source.toFile());
        }
        try (var files = new DraftFiles(directory, () -> storage)) {
            var error = new SQLException("Neuspješan upis");
            assertSame(error, assertThrows(SQLException.class, () -> AccountTransaction.execute(c -> {
                files.removeAfterCommit(7, key, 1);
                var first = files.store(7, source, 10000);
                try (var insert = c.prepareStatement("INSERT INTO pdf_datoteke VALUES (2, ?, 5)")) {
                    insert.setString(1, first.key());
                    insert.executeUpdate();
                }
                files.store(7, source, 10000);
                throw error;
            }, null, connections, outcome -> files.finish(outcome, cleanup))));
            verify(storage, times(2)).delete(anyString());
            verify(storage, never()).delete(key);
        }
        assertEquals(0, count("SELECT COUNT(*) FROM pdf_datoteke"));
        assertEquals(2, count("SELECT COUNT(DISTINCT opis) FROM audit_log WHERE akcija='DELETE' AND korisnik_id=5"));
    }

    @Test
    void checksKeyAgainAfterCommitAndKeepsNewReference() throws Exception {
        try (var files = new DraftFiles(directory, () -> storage);
             var insert = db.prepareStatement("INSERT INTO pdf_datoteke VALUES (2, ?, 5)")) {
            files.removeAfterCommit(7, key, 1);
            insert.setString(1, key);
            insert.executeUpdate();
            files.finish(COMMITTED, cleanup);
            verifyNoInteractions(storage);
        }
        assertEquals(0, count("SELECT COUNT(*) FROM audit_log WHERE akcija='DELETE'"));
    }

    @Test
    void unknownOutcomeAndForeignOrMalformedKeysCannotDelete() throws SQLException {
        try (var files = new DraftFiles(directory, () -> storage)) {
            assertThrows(IllegalArgumentException.class, () -> files.removeAfterCommit(8, key, 1));
            assertThrows(IllegalArgumentException.class, () -> files.removeAfterCommit(7, "r2/prijava-7/../x.pdf", 1));
            files.removeAfterCommit(7, key, 1);
            files.finish(UNKNOWN, cleanup);
            verifyNoInteractions(storage);
        }
        assertEquals(1, count("SELECT COUNT(*) FROM audit_log WHERE akcija='OTHER' AND opis LIKE 'Nepoznat ishod%'"));
    }

    @Test
    void missingAuditOrFailedReferenceCheckPreventsDeletion() throws Exception {
        try (var sql = db.createStatement(); var files = new DraftFiles(directory, () -> storage)) {
            files.removeAfterCommit(7, key, 1);
            sql.execute("DROP TABLE backup_evidencija");
            files.finish(COMMITTED, cleanup);
            verifyNoInteractions(storage);
            sql.execute("CREATE TABLE backup_evidencija(id BIGINT, storage_kljuc VARCHAR)");
            sql.execute("DROP TABLE audit_log");
            files.finish(COMMITTED, cleanup);
            verifyNoInteractions(storage);
        }
    }

    @Test
    void failedR2RequestIsAuditedWithoutClaimingSuccess() throws Exception {
        doThrow(new IllegalStateException("R2")).when(storage).delete(key);
        try (var files = new DraftFiles(directory, () -> storage)) {
            files.removeAfterCommit(7, key, 1);
            files.finish(COMMITTED, cleanup);
            verify(storage).delete(key);
        }
        assertEquals(0, count("SELECT COUNT(*) FROM audit_log WHERE akcija='DELETE'"));
        assertEquals(1, count("SELECT COUNT(*) FROM audit_log WHERE opis LIKE '%nije potvrđeno%'"));
    }

    private int count(String query) throws SQLException {
        try (var sql = db.createStatement(); var row = sql.executeQuery(query)) {
            assertTrue(row.next());
            return row.getInt(1);
        }
    }
}
