package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusDokumenta;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DocumentReviewServiceTest {
    private Connection keeper;
    private String url;
    private DocumentReviewService service;

    @BeforeEach
    void setup() throws SQLException {
        url = "jdbc:h2:mem:ves51_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        service = new DocumentReviewService(() -> DriverManager.getConnection(url));
        try (var s = keeper.createStatement()) {
            s.execute("CREATE TABLE uloge (id BIGINT PRIMARY KEY, sifra VARCHAR(30))");
            s.execute("INSERT INTO uloge VALUES (1,'ADMIN'),(2,'KOMISIJA'),(3,'STUDENT')");
            s.execute("CREATE TABLE korisnici (id BIGINT PRIMARY KEY, aktivan BOOLEAN, uloga_id BIGINT, lozinka_hash VARCHAR(100))");
            s.execute("INSERT INTO korisnici VALUES (1,TRUE,1,'hash'),(2,TRUE,2,'hash'),(3,TRUE,2,'hash'),(4,TRUE,3,'hash')");
            s.execute("CREATE TABLE konkursi (id BIGINT PRIMARY KEY, status VARCHAR(30))");
            s.execute("INSERT INTO konkursi VALUES (5,'ZATVOREN')");
            s.execute("CREATE TABLE prijave (id BIGINT PRIMARY KEY, konkurs_id BIGINT, status VARCHAR(30))");
            s.execute("INSERT INTO prijave VALUES (10,5,'U_PROVJERI'),(11,5,'U_PROVJERI')");
            s.execute("CREATE TABLE dodjele_prijava (id BIGINT PRIMARY KEY, prijava_id BIGINT, komisija_korisnik_id BIGINT, status VARCHAR(30))");
            s.execute("INSERT INTO dodjele_prijava VALUES (1,10,2,'U_OBRADI'),(2,11,3,'DODIJELJENA')");
            s.execute("CREATE TABLE clanovi_komisije_konkursa (konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN)");
            s.execute("INSERT INTO clanovi_komisije_konkursa VALUES (5,2,TRUE),(5,3,TRUE)");
            s.execute("""
                    CREATE TABLE dokumenti_prijave (
                        id BIGINT PRIMARY KEY, prijava_id BIGINT, zahtjev_dokumenta_id BIGINT,
                        subjekt_kljuc BIGINT, redni_broj INT, verzija INT, status VARCHAR(30),
                        napomena_komisije VARCHAR(3000), pregledao_korisnik_id BIGINT
                    )
                    """);
            s.execute("""
                    INSERT INTO dokumenti_prijave VALUES
                        (100,10,1,0,1,1,'NA_CEKANJU',NULL,NULL),
                        (101,10,1,0,1,2,'NA_CEKANJU',NULL,NULL),
                        (102,10,2,0,1,1,'NA_CEKANJU',NULL,NULL),
                        (103,11,1,0,1,1,'NA_CEKANJU',NULL,NULL)
                    """);
        }
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    private SessionUser login(long userId, Role role) {
        User user = new User();
        user.setId(userId);
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setKorisnickoIme("test" + userId);
        user.setEmail("test@example.com");
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }

    private void execute(String sql) throws SQLException {
        try (var s = keeper.createStatement()) { s.executeUpdate(sql); }
    }

    private void assertReview(long id, StatusDokumenta status, String note, Long reviewer) throws SQLException {
        try (var ps = keeper.prepareStatement("SELECT status,napomena_komisije,pregledao_korisnik_id FROM dokumenti_prijave WHERE id=?")) {
            ps.setLong(1, id);
            try (var rows = ps.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(status.name(), rows.getString(1));
                assertEquals(note, rows.getString(2));
                assertEquals(reviewer, rows.getObject(3, Long.class));
            }
        }
    }

    @Test void approvalWithOptionalNoteAndRejectionWithRequiredNote() throws SQLException {
        var actor = login(2, Role.KOMISIJA);
        service.review(actor, 10, 101, StatusDokumenta.ODOBREN, "   ");
        service.review(actor, 10, 102, StatusDokumenta.ODBIJEN, "  Nedostaje ovjera.  ");
        assertReview(101, StatusDokumenta.ODOBREN, null, 2L);
        assertReview(102, StatusDokumenta.ODBIJEN, "Nedostaje ovjera.", 2L);
        assertInReview();
    }

    @Test void approvalsAreIndependentForEachMemberAndAttachmentNumber() throws SQLException {
        var actor = login(2, Role.KOMISIJA);
        execute("""
                INSERT INTO dokumenti_prijave VALUES
                    (104,10,1,7,1,1,'NA_CEKANJU',NULL,NULL),
                    (105,10,1,0,2,1,'NA_CEKANJU',NULL,NULL)
                """);
        service.review(actor, 10, 101, StatusDokumenta.ODOBREN, null);
        assertInReview();
        assertReview(104, StatusDokumenta.NA_CEKANJU, null, null);
        assertReview(105, StatusDokumenta.NA_CEKANJU, null, null);
        for (long id : new long[]{102, 104, 105}) {
            service.review(actor, 10, id, StatusDokumenta.ODOBREN, null);
            assertReview(id, StatusDokumenta.ODOBREN, null, 2L);
        }
        assertReview(100, StatusDokumenta.NA_CEKANJU, null, null);
        assertReview(103, StatusDokumenta.NA_CEKANJU, null, null);
    }

    private void assertInReview() throws SQLException {
        try (var statement = keeper.createStatement();
             var rows = statement.executeQuery("SELECT status FROM prijave WHERE id=10")) {
            assertTrue(rows.next());
            assertEquals("U_PROVJERI", rows.getString(1));
        }
    }

    @Test void rejectsBlankReasonLongNoteAndUnsupportedDecision() {
        var actor = login(2, Role.KOMISIJA);
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 0, 101, StatusDokumenta.ODOBREN, null));
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 10, 0, StatusDokumenta.ODOBREN, null));
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODBIJEN, "  "));
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODOBREN, "a".repeat(2001)));
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 10, 101, StatusDokumenta.DOPUNA_TRAZENA, "Dopuna"));
        assertEquals("a".repeat(2000), DocumentReviewService.validateNote(StatusDokumenta.ODOBREN, "a".repeat(2000)));
    }

    @Test void administratorStudentAndLoggedOutUserCannotDecide() {
        var admin = login(1, Role.ADMIN);
        assertThrows(SecurityException.class, () -> service.review(admin, 10, 101, StatusDokumenta.ODOBREN, null));
        var student = login(4, Role.STUDENT);
        assertThrows(SecurityException.class, () -> service.review(student, 10, 101, StatusDokumenta.ODOBREN, null));
        var expired = login(2, Role.KOMISIJA);
        Session.clear();
        assertThrows(SecurityException.class, () -> service.review(expired, 10, 101, StatusDokumenta.ODOBREN, null));
    }

    @Test void otherAssignmentAndDocumentOfOtherApplicationAreRejected() throws SQLException {
        var actor = login(2, Role.KOMISIJA);
        assertThrows(SecurityException.class, () -> service.review(actor, 11, 103, StatusDokumenta.ODOBREN, null));
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 10, 103, StatusDokumenta.ODOBREN, null));
        assertReview(103, StatusDokumenta.NA_CEKANJU, null, null);
    }

    @Test void olderVersionAndAlreadyReviewedDocumentCannotBeChanged() throws SQLException {
        var actor = login(2, Role.KOMISIJA);
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 10, 100, StatusDokumenta.ODOBREN, null));
        service.review(actor, 10, 101, StatusDokumenta.ODOBREN, "Prva odluka");
        assertThrows(IllegalArgumentException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODBIJEN, "Druga odluka"));
        assertReview(100, StatusDokumenta.NA_CEKANJU, null, null);
        assertReview(101, StatusDokumenta.ODOBREN, "Prva odluka", 2L);
    }

    @Test void completedCancelledOrInactiveAssignmentsCannotDecide() throws SQLException {
        var actor = login(2, Role.KOMISIJA);
        for (String status : new String[]{"ZAVRSENA", "OTKAZANA"}) {
            execute("UPDATE dodjele_prijava SET status='" + status + "' WHERE id=1");
            assertThrows(SecurityException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODOBREN, null));
        }
        execute("UPDATE dodjele_prijava SET status='U_OBRADI' WHERE id=1");
        execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE korisnik_id=2");
        assertThrows(SecurityException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODOBREN, null));
        assertReview(101, StatusDokumenta.NA_CEKANJU, null, null);
    }

    @Test void committeeCanReadButCannotApproveOrRejectOutsideClosedCompetition() throws SQLException {
        var actor = login(2, Role.KOMISIJA);
        for (String status : new String[]{"OTVOREN", "NACRT", "OBJAVLJEN", "ARHIVIRAN"}) {
            execute("UPDATE konkursi SET status='" + status + "' WHERE id=5");
            assertThrows(SecurityException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODOBREN, null));
            assertThrows(SecurityException.class, () -> service.review(actor, 10, 102, StatusDokumenta.ODBIJEN, "Razlog"));
            assertReview(101, StatusDokumenta.NA_CEKANJU, null, null);
            assertReview(102, StatusDokumenta.NA_CEKANJU, null, null);
        }
        execute("UPDATE konkursi SET status='OTVOREN' WHERE id=5");
        assertTrue(new org.example.dao.AssignmentDao().lockReviewAccess(keeper, 10, 2));
        execute("UPDATE konkursi SET status='ZATVOREN' WHERE id=5");
        service.review(actor, 10, 101, StatusDokumenta.ODOBREN, null);
        service.review(actor, 10, 102, StatusDokumenta.ODBIJEN, "Razlog");
        assertReview(101, StatusDokumenta.ODOBREN, null, 2L);
        assertReview(102, StatusDokumenta.ODBIJEN, "Razlog", 2L);
    }

    @Test void inactiveAccountAndFinalizedApplicationCannotDecide() throws SQLException {
        var actor = login(2, Role.KOMISIJA);
        execute("UPDATE korisnici SET aktivan=FALSE WHERE id=2");
        assertThrows(SecurityException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODOBREN, null));
        execute("UPDATE korisnici SET aktivan=TRUE WHERE id=2");
        execute("UPDATE prijave SET status='BODOVANA' WHERE id=10");
        assertThrows(SecurityException.class, () -> service.review(actor, 10, 101, StatusDokumenta.ODOBREN, null));
        assertReview(101, StatusDokumenta.NA_CEKANJU, null, null);
    }
}
