package org.example.service;

import org.example.dao.DocumentDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.sql.DriverManager;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.util.ConnectionProvider;
import static org.mockito.Mockito.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class DocumentPreviewServiceTest {
    @TempDir Path root;
    private static final String NAME = "12345678-1234-1234-1234-123456789abc.pdf";
    private static final byte[] DATA = {1, 2, 3, 4};

    private DocumentPreviewService service() {
        return new DocumentPreviewService(() -> { throw new AssertionError("No DB call expected"); },
                root, () -> { throw new AssertionError("No R2 call expected"); });
    }

    private DocumentDao.PdfMetadata metadata(String key, long size, byte[] hashContent) throws Exception {
        return new DocumentDao.PdfMetadata(1, "test.pdf", NAME, key, size, "application/pdf",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(hashContent)), 1L, null);
    }

    @AfterEach void clearSession() { Session.clear(); }

    @Test void missingOrStudentSessionRejectedBeforeDatabase() {
        assertThrows(SecurityException.class, () -> service().open(null, 1, 1));
        User user = new User();
        user.setId(1L);
        user.setKorisnickoIme("test");
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("test@example.com");
        for (Role role : new Role[]{Role.STUDENT}) {
            Session.setCurrentUser(new AuthUser(user, role));
            assertThrows(SecurityException.class, () -> service().open(Session.getCurrentUser(), 1, 1));
        }
        Session.setCurrentUser(new AuthUser(user, Role.ADMIN));
        assertThrows(IllegalArgumentException.class, () -> service().open(Session.getCurrentUser(), 0, 1));
    }

    @Test void localDocumentAndOldFlatKeyAreVerified() throws Exception {
        Files.createDirectory(root.resolve("prijava-1"));
        Files.write(root.resolve("prijava-1").resolve(NAME), DATA);
        Files.write(root.resolve(NAME), DATA);
        assertArrayEquals(DATA, service().download(1, metadata("prijava-1/" + NAME, DATA.length, DATA)));
        assertArrayEquals(DATA, service().download(1, metadata(NAME, DATA.length, DATA)));
    }

    @Test void traversalAndOtherApplicationKeyAreRejected() throws Exception {
        for (String key : new String[]{"../" + NAME, "prijava-2/" + NAME, "r2/prijava-2/" + NAME}) {
            var metadata = metadata(key, DATA.length, DATA);
            assertThrows(IllegalArgumentException.class, () -> service().download(1, metadata));
        }
    }

    @Test void demoDocumentReportsUnavailable() throws Exception {
        var meta = metadata("demo/test.pdf", DATA.length, DATA);
        var ex = assertThrows(IllegalArgumentException.class, () -> service().download(1, meta));
        assertTrue(ex.getMessage().contains("demonstracijski"));
    }

    @Test void missingLocalDocumentRejected() throws Exception {
        var metadata = metadata(NAME, DATA.length, DATA);
        assertThrows(IllegalArgumentException.class, () -> service().download(1, metadata));
    }

    @Test void hashAndSizeMismatchAreRejected() throws Exception {
        var metadata = metadata(NAME, DATA.length, DATA);
        assertArrayEquals(DATA, DocumentPreviewService.verifiedBytes(new ByteArrayInputStream(DATA), metadata));
        assertThrows(IllegalArgumentException.class, () ->
                DocumentPreviewService.verifiedBytes(new ByteArrayInputStream(new byte[]{4, 3, 2, 1}), metadata));
        assertThrows(IllegalArgumentException.class, () ->
                DocumentPreviewService.verifiedBytes(new ByteArrayInputStream(new byte[]{1, 2, 3, 4, 5}), metadata));
    }

    @Test void authorizedPreviewDownloadsR2AndWritesAuditWithoutChangingStatus() throws Exception {
        String url = "jdbc:h2:mem:ves50_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        ConnectionProvider connections = () -> DriverManager.getConnection(url);
        byte[] pdf;
        try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(out);
            pdf = out.toByteArray();
        }
        var meta = metadata("r2/prijava-1/" + NAME, pdf.length, pdf);
        var remote = mock(FileStorageService.class);
        when(remote.download(meta.storageKey())).thenAnswer(invocation -> new ByteArrayInputStream(pdf));
        try (var c = connections.getConnection(); var st = c.createStatement()) {
            st.execute("CREATE TABLE uloge (id BIGINT PRIMARY KEY, sifra VARCHAR(30))");
            st.execute("CREATE TABLE korisnici (id BIGINT PRIMARY KEY, aktivan BOOLEAN, uloga_id BIGINT, lozinka_hash VARCHAR(100))");
            st.execute("INSERT INTO uloge VALUES (1, 'ADMIN')");
            st.execute("INSERT INTO korisnici VALUES (1, TRUE, 1, 'hash')");
            st.execute("INSERT INTO uloge VALUES (2, 'KOMISIJA')");
            st.execute("INSERT INTO korisnici VALUES (2, TRUE, 2, 'hash'), (3, TRUE, 2, 'hash')");
            st.execute("CREATE TABLE prijave (id BIGINT PRIMARY KEY, konkurs_id BIGINT)");
            st.execute("INSERT INTO prijave VALUES (1, 10)");
            st.execute("CREATE TABLE dodjele_prijava (id BIGINT PRIMARY KEY, prijava_id BIGINT, komisija_korisnik_id BIGINT, status VARCHAR(30))");
            st.execute("INSERT INTO dodjele_prijava VALUES (1, 1, 2, 'DODIJELJENA')");
            st.execute("CREATE TABLE clanovi_komisije_konkursa (konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN)");
            st.execute("INSERT INTO clanovi_komisije_konkursa VALUES (10, 2, TRUE), (10, 3, TRUE)");
            st.execute("""
                    CREATE TABLE dokumenti_prijave (id BIGINT PRIMARY KEY, prijava_id BIGINT,
                       zahtjev_dokumenta_id BIGINT, clan_domacinstva_id BIGINT, pdf_datoteka_id BIGINT,
                       redni_broj INT, verzija INT, status VARCHAR(30), napomena_komisije VARCHAR(255),
                       pregledao_korisnik_id BIGINT, pregledano_at TIMESTAMP, kreiran_at TIMESTAMP)
                    """);
            st.execute("INSERT INTO dokumenti_prijave VALUES (7, 1, 1, NULL, 1, 1, 1, 'NA_CEKANJU', NULL, NULL, NULL, CURRENT_TIMESTAMP)");
            st.execute("""
                    CREATE TABLE pdf_datoteke (id BIGINT PRIMARY KEY, originalni_naziv VARCHAR(255),
                        sigurni_naziv VARCHAR(255), storage_kljuc VARCHAR(500), velicina_bajta BIGINT,
                        mime_tip VARCHAR(50), sha256_hash VARCHAR(64), postavio_korisnik_id BIGINT,
                        postavljeno_at TIMESTAMP)
                    """);
            try (var ps = c.prepareStatement("INSERT INTO pdf_datoteke VALUES (1, ?, ?, ?, ?, ?, ?, 1, CURRENT_TIMESTAMP)")) {
                ps.setString(1, meta.originalName());
                ps.setString(2, meta.safeName());
                ps.setString(3, meta.storageKey());
                ps.setLong(4, meta.sizeBytes());
                ps.setString(5, meta.mimeType());
                ps.setString(6, meta.sha256());
                ps.executeUpdate();
            }
            st.execute("CREATE TABLE audit_log (korisnik_id BIGINT, akcija VARCHAR(40), entitet VARCHAR(100), entitet_id BIGINT, opis VARCHAR(255))");
        }
        User user = new User();
        user.setId(1L);
        user.setIme("Test");
        user.setPrezime("Admin");
        user.setKorisnickoIme("admin");
        user.setEmail("admin@example.com");
        Session.setCurrentUser(new AuthUser(user, Role.ADMIN));
        var actor = Session.getCurrentUser();
        var service = new DocumentPreviewService(connections, root, () -> remote);
        assertThrows(IllegalArgumentException.class, () -> service.open(actor, 2, 7));
        verify(remote, never()).download(anyString());
        assertEquals(1, service.open(actor, 1, 7).pageCount());
        verify(remote).download(meta.storageKey());
        verify(remote).close();
        try (var c = connections.getConnection(); var st = c.createStatement()) {
            try (var rows = st.executeQuery("SELECT akcija, entitet_id FROM audit_log")) {
                assertTrue(rows.next());
                assertEquals("DOCUMENT_DOWNLOAD", rows.getString(1));
                assertEquals(7L, rows.getLong(2));
                assertFalse(rows.next());
            }
            try (var rows = st.executeQuery("SELECT status FROM dokumenti_prijave WHERE id=7")) {
                assertTrue(rows.next());
                assertEquals("NA_CEKANJU", rows.getString(1));
            }
        }
        try {
            user.setId(3L);
            Session.setCurrentUser(new AuthUser(user, Role.KOMISIJA));
            var unassigned = Session.getCurrentUser();
            assertThrows(SecurityException.class, () -> service.open(unassigned, 1, 7));
            verify(remote, times(1)).download(meta.storageKey());

            user.setId(2L);
            Session.setCurrentUser(new AuthUser(user, Role.KOMISIJA));
            var assigned = Session.getCurrentUser();
            assertEquals(1, service.open(assigned, 1, 7).pageCount());
            service.checkAccess(assigned, 1, 7);
            verify(remote, times(2)).download(meta.storageKey());
            try (var c = connections.getConnection(); var st = c.createStatement()) {
                st.execute("UPDATE dodjele_prijava SET status='OTKAZANA' WHERE id=1");
            }
            assertThrows(SecurityException.class, () -> service.open(assigned, 1, 7));
            assertThrows(SecurityException.class, () -> service.checkAccess(assigned, 1, 7));
            verify(remote, times(2)).download(meta.storageKey());
            try (var c = connections.getConnection(); var st = c.createStatement()) {
                st.execute("UPDATE dodjele_prijava SET status='DODIJELJENA' WHERE id=1");
                st.execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE korisnik_id=2");
            }
            assertThrows(SecurityException.class, () -> service.open(assigned, 1, 7));
            verify(remote, times(2)).download(meta.storageKey());
        } finally {
            try (var c = connections.getConnection(); var st = c.createStatement()) {
                st.execute("SHUTDOWN");
            }
        }
    }
}
