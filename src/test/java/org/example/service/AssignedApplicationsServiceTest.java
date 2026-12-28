package org.example.service;

import org.example.model.AssignedApplicationRow;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.*;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.example.model.StatusDodjele.*;
import static org.example.model.StatusPrijave.*;
import static org.junit.jupiter.api.Assertions.*;

class AssignedApplicationsServiceTest {
    private String url;
    private Connection database;
    private AssignedApplicationsService service;

    @BeforeEach void setUp() throws SQLException {
        url = "jdbc:h2:mem:ves55_" + UUID.randomUUID() + ";MODE=MySQL";
        database = DriverManager.getConnection(url);
        service = new AssignedApplicationsService(() -> DriverManager.getConnection(url));
        execute("CREATE TABLE uloge (id BIGINT PRIMARY KEY, sifra VARCHAR(30) UNIQUE)");
        execute("INSERT INTO uloge VALUES (1,'ADMIN'),(2,'KOMISIJA'),(3,'STUDENT')");
        execute("""
                CREATE TABLE korisnici (id BIGINT PRIMARY KEY, uloga_id BIGINT, aktivan BOOLEAN,
                    lozinka_hash VARCHAR(255) NOT NULL)
                """);
        execute("INSERT INTO korisnici VALUES (1,1,TRUE,'test'),(7,2,TRUE,'test'),(8,2,TRUE,'test'),(9,3,TRUE,'test')");
        execute("CREATE TABLE konkursi (id BIGINT PRIMARY KEY, naziv VARCHAR(100), akademska_godina VARCHAR(20))");
        execute("INSERT INTO konkursi VALUES (10,'Konkurs A','2026/2027'),(20,'Konkurs B','2026/2027'),(30,'Konkurs C','2027/2028')");
        execute("""
                CREATE TABLE clanovi_komisije_konkursa (konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN,
                    PRIMARY KEY (konkurs_id, korisnik_id))
                """);
        execute("INSERT INTO clanovi_komisije_konkursa VALUES (10,7,TRUE),(10,8,TRUE),(20,7,FALSE),(30,7,TRUE),(30,8,TRUE)");
        execute("""
                CREATE TABLE prijave (id BIGINT PRIMARY KEY, student_id BIGINT, konkurs_id BIGINT,
                    broj_protokola VARCHAR(50), status VARCHAR(30), vrijeme_zaprimanja TIMESTAMP)
                """);
        execute("""
                INSERT INTO prijave VALUES
                    (1,101,10,'P-001','PODNESENA', TIMESTAMP '2026-12-01 12:00:00'),
                    (2,102,10,'P-002','U_PROVJERI', NULL),
                    (3,103,20,'P-003','PODNESENA', NULL),
                    (4,104,10,'P-004','PODNESENA', NULL),
                    (5,105,10,'P-005','PROVJERENA', NULL),
                    (6,106,10,'P-006','PODNESENA', NULL),
                    (7,107,30,'P_%07','DOPUNA_TRAZENA', NULL),
                    (8,108,30,'P-008','PODNESENA', NULL)
                """);
        execute("""
                CREATE TABLE dodjele_prijava (id BIGINT PRIMARY KEY, prijava_id BIGINT UNIQUE,
                    komisija_korisnik_id BIGINT, status VARCHAR(30), dodijeljeno_at TIMESTAMP)
                """);
        execute("""
                INSERT INTO dodjele_prijava VALUES
                    (1,1,7,'DODIJELJENA',TIMESTAMP '2026-12-15 12:00:00'),
                    (2,2,8,'DODIJELJENA',TIMESTAMP '2026-12-15 12:00:00'),
                    (3,3,7,'U_OBRADI',TIMESTAMP '2026-12-15 12:00:00'),
                    (4,4,7,'OTKAZANA',TIMESTAMP '2026-12-15 12:00:00'),
                    (5,5,7,'ZAVRSENA',TIMESTAMP '2026-12-16 12:00:00'),
                    (7,7,7,'U_OBRADI',TIMESTAMP '2026-12-17 12:00:00'),
                    (8,8,8,'U_OBRADI',TIMESTAMP '2026-12-17 12:00:00')
                """);
    }

    @AfterEach void tearDown() throws SQLException {
        Session.clear();
        if (database != null) database.close();
    }

    @Test void onlyOwnActiveNonCancelledAssignmentsAndCompetitions() throws SQLException {
        var snapshot = service.load(login(7, Role.KOMISIJA));
        assertEquals(List.of(7L, 5L, 1L), ids(snapshot.rows()));
        assertEquals(List.of(10L, 30L), snapshot.competitions().stream().map(AssignedApplications.Competition::id).toList());
        assertEquals("Konkurs A (2026/2027)", snapshot.competitions().getFirst().label());
        assertEquals(List.of(8L, 2L), ids(service.load(login(8, Role.KOMISIJA)).rows()));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.rows().clear());
    }

    @Test void filtersCombineWithoutWideningScopeAndSearchIsLiteral() throws SQLException {
        var snapshot = service.load(login(7, Role.KOMISIJA));
        assertEquals(List.of(1L), ids(snapshot.filter(10L, PODNESENA, DODIJELJENA, " p-001 ")));
        assertEquals(List.of(7L), ids(snapshot.filter(30L, DOPUNA_TRAZENA, U_OBRADI, "_%")));
        assertEquals(List.of(5L), ids(snapshot.filter(null, null, ZAVRSENA, "105")));
        assertTrue(snapshot.filter(20L, null, null, "").isEmpty());
        assertTrue(snapshot.filter(null, null, null, "P-002").isEmpty());
        assertTrue(snapshot.filter(null, null, null, "' OR 1=1 --").isEmpty());
        assertTrue(snapshot.filter(null, null, null, "10").isEmpty());
        assertEquals(3, snapshot.filter(null, null, null, null).size());
        assertEquals(3, snapshot.rows().size());
    }

    @Test void reloadingReflectsReassignmentCancellationMembershipAndStatusChanges() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        assertEquals(List.of(7L, 5L, 1L), ids(service.load(actor).rows()));
        execute("UPDATE dodjele_prijava SET komisija_korisnik_id=8 WHERE prijava_id=1");
        execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE konkurs_id=30 AND korisnik_id=7");
        execute("UPDATE prijave SET status='BODOVANA' WHERE id=5");
        var refreshed = service.load(actor);
        assertEquals(List.of(5L), ids(refreshed.rows()));
        assertEquals(BODOVANA, refreshed.rows().getFirst().applicationStatus());
        assertEquals(1, refreshed.competitions().size());
        execute("UPDATE dodjele_prijava SET status='OTKAZANA' WHERE prijava_id=5");
        assertTrue(service.load(actor).rows().isEmpty());
        assertTrue(service.load(actor).competitions().isEmpty());
    }

    @Test void inactiveAccountAndChangedDatabaseRoleAreRejected() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        execute("UPDATE korisnici SET aktivan=FALSE WHERE id=7");
        assertThrows(SecurityException.class, () -> service.load(actor));
        execute("UPDATE korisnici SET aktivan=TRUE, uloga_id=3 WHERE id=7");
        assertThrows(SecurityException.class, () -> service.load(actor));
    }

    @Test void wrongRoleMissingAndForgedSessionRejectedBeforeDatabase() {
        var noDatabase = new AssignedApplicationsService(() -> {
            throw new AssertionError("Must not open database");
        });
        assertThrows(SecurityException.class, () -> noDatabase.load(null));
        var admin = login(1, Role.ADMIN);
        assertThrows(SecurityException.class, () -> noDatabase.load(admin));
        var student = login(9, Role.STUDENT);
        assertThrows(SecurityException.class, () -> noDatabase.load(student));
        var old = login(7, Role.KOMISIJA);
        var current = login(8, Role.KOMISIJA);
        assertThrows(SecurityException.class, () -> noDatabase.load(old));
        var forged = new SessionUser(7L, current.korisnickoIme(), current.ime(), current.prezime(),
                current.email(), Role.KOMISIJA);
        assertThrows(SecurityException.class, () -> noDatabase.load(forged));
        Session.clear();
        assertThrows(SecurityException.class, () -> noDatabase.load(current));
    }

    @Test void sharedDetailsAndDocumentGuardRechecksAssignmentOnDirectAccess() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        try (var c = DriverManager.getConnection(url)) {
            c.setAutoCommit(false);
            ApplicationReviewAccess.requireApplication(c, actor, 1);
            assertThrows(SecurityException.class, () -> ApplicationReviewAccess.requireApplication(c, actor, 2));
            assertThrows(SecurityException.class, () -> ApplicationReviewAccess.requireApplication(c, actor, 3));
            assertThrows(SecurityException.class, () -> ApplicationReviewAccess.requireApplication(c, actor, 4));
            assertThrows(SecurityException.class, () -> ApplicationReviewAccess.requireApplication(c, actor, 6));
            c.rollback();
        }
        execute("UPDATE dodjele_prijava SET komisija_korisnik_id=8 WHERE prijava_id=1");
        try (var c = DriverManager.getConnection(url)) {
            c.setAutoCommit(false);
            assertThrows(SecurityException.class, () -> ApplicationReviewAccess.requireApplication(c, actor, 1));
            c.rollback();
        }
    }

    private void execute(String sql) throws SQLException {
        try (var statement = database.createStatement()) { statement.execute(sql); }
    }

    private static List<Long> ids(List<AssignedApplicationRow> rows) {
        return rows.stream().map(AssignedApplicationRow::applicationId).toList();
    }

    private static SessionUser login(long id, Role role) {
        var user = new User(2, "Test", "Korisnik", "test." + id, null, null, true);
        user.setId(id);
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }
}
