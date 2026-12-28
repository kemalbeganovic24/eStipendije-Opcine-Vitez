package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AssignmentDistributionServiceTest {
    private Connection keeper;
    private String url;
    private AssignmentDistributionService service;

    @BeforeEach void setup() throws SQLException {
        url = "jdbc:h2:mem:ves54_" + UUID.randomUUID() + ";MODE=MySQL;LOCK_TIMEOUT=10000";
        keeper = DriverManager.getConnection(url);
        execute("""
                CREATE TABLE konkursi (id BIGINT PRIMARY KEY,naziv VARCHAR(255),akademska_godina VARCHAR(20),
                  opis VARCHAR(255),ukupan_budzet DECIMAL(12,2),broj_stipendija BIGINT,datum_od TIMESTAMP,
                  datum_do TIMESTAMP,rok_dopune TIMESTAMP,rok_zalbi TIMESTAMP,status VARCHAR(30),
                  kreirao_korisnik_id BIGINT,izmijenio_korisnik_id BIGINT,kreiran_at TIMESTAMP,azuriran_at TIMESTAMP)
                """);
        execute("INSERT INTO konkursi (id,naziv,status,kreirao_korisnik_id) VALUES (10,'A','ZATVOREN',1),(20,'B','OTVOREN',1)");
        execute("CREATE TABLE uloge (id INT PRIMARY KEY, sifra VARCHAR(20))");
        execute("INSERT INTO uloge VALUES (1,'ADMIN'),(2,'KOMISIJA'),(3,'STUDENT')");
        execute("""
                CREATE TABLE korisnici (id BIGINT PRIMARY KEY, uloga_id INT, aktivan BOOLEAN,
                    ime VARCHAR(100), prezime VARCHAR(100), lozinka_hash VARCHAR(255))
                """);
        execute("""
                INSERT INTO korisnici VALUES (1,1,TRUE,'Admin','Test','hash'),
                  (2,2,TRUE,'A','Test','hash'),(3,2,TRUE,'B','Test','hash'),
                  (4,2,FALSE,'Inactive','Test','hash'),(5,2,TRUE,'Removed','Test','hash'),
                  (6,3,TRUE,'Student','Test','hash'),(7,2,TRUE,'Other','Test','hash')
                """);
        execute("ALTER TABLE korisnici ADD korisnicko_ime VARCHAR(100)");
        execute("ALTER TABLE korisnici ADD email VARCHAR(255)");
        execute("UPDATE korisnici SET korisnicko_ime='test', email='test@example.invalid'");
        execute("CREATE TABLE clanovi_komisije_konkursa (konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN, PRIMARY KEY(konkurs_id,korisnik_id))");
        execute("INSERT INTO clanovi_komisije_konkursa VALUES (10,2,TRUE),(10,3,TRUE),(10,4,TRUE),(10,5,FALSE),(10,6,TRUE),(20,7,TRUE)");
        execute("CREATE TABLE prijave (id BIGINT PRIMARY KEY, konkurs_id BIGINT, status VARCHAR(30))");
        execute("""
                INSERT INTO prijave VALUES (1,10,'PODNESENA'),(2,10,'PODNESENA'),(3,10,'PODNESENA'),
                  (4,10,'PODNESENA'),(5,10,'DRAFT'),(6,10,'POVUCENA'),(7,10,'ODOBRENA'),
                  (8,10,'PODNESENA'),(9,20,'PODNESENA'),(10,10,'PODNESENA')
                """);
        execute("""
                CREATE TABLE dodjele_prijava (id BIGINT AUTO_INCREMENT PRIMARY KEY, prijava_id BIGINT UNIQUE,
                  komisija_korisnik_id BIGINT, dodijelio_korisnik_id BIGINT, status VARCHAR(20) DEFAULT 'DODIJELJENA')
                """);
        execute("""
                INSERT INTO dodjele_prijava (prijava_id,komisija_korisnik_id,dodijelio_korisnik_id,status)
                VALUES (1,2,1,'ZAVRSENA'),(8,3,1,'OTKAZANA'),(9,3,1,'DODIJELJENA')
                """);
        execute("""
                CREATE TABLE audit_log (id BIGINT AUTO_INCREMENT PRIMARY KEY, korisnik_id BIGINT,
                  akcija VARCHAR(20), entitet VARCHAR(100), entitet_id BIGINT, opis VARCHAR(255))
                """);
        login(1, Role.ADMIN);
        service = new AssignmentDistributionService(() -> DriverManager.getConnection(url), new Random(42));
    }

    @AfterEach void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @Test void distributesOnlyEligibleApplicationsAndPreservesExistingRows() throws SQLException {
        var result = service.distribute(Session.getCurrentUser(), 10);
        assertEquals(4, result.assigned());
        assertEquals(2, result.members().size());
        assertEquals(5, result.members().stream().mapToInt(AssignmentDistributionService.MemberLoad::total).sum());
        assertEquals(1, Math.abs(result.members().get(0).total() - result.members().get(1).total()));
        assertEquals(7, count("SELECT COUNT(*) FROM dodjele_prijava"));
        assertEquals(4, count("SELECT COUNT(*) FROM dodjele_prijava WHERE prijava_id IN (2,3,4,10) AND komisija_korisnik_id IN (2,3) AND status='DODIJELJENA'"));
        assertEquals(1, count("SELECT COUNT(*) FROM dodjele_prijava WHERE prijava_id=1 AND komisija_korisnik_id=2 AND status='ZAVRSENA'"));
        assertEquals(1, count("SELECT COUNT(*) FROM dodjele_prijava WHERE prijava_id=8 AND status='OTKAZANA'"));
        assertEquals(0, count("SELECT COUNT(*) FROM dodjele_prijava WHERE prijava_id IN (5,6,7)"));
        assertEquals(4, count("""
                SELECT COUNT(*) FROM audit_log a JOIN dodjele_prijava d ON d.id=a.entitet_id
                WHERE a.korisnik_id=1 AND a.akcija='INSERT' AND a.entitet='dodjele_prijava'
                  AND d.prijava_id IN (2,3,4,10)
                """));
        assertEquals(4, count("SELECT COUNT(*) FROM prijave WHERE id IN (2,3,4,10) AND status='PODNESENA'"));
        assertEquals(0, service.distribute(Session.getCurrentUser(), 10).assigned());
        assertEquals(4, count("SELECT COUNT(*) FROM audit_log"));
    }

    @Test void overviewCountsOnlyRelevantApplicationsAndRefreshesAfterDistribution() throws SQLException {
        var actor = Session.getCurrentUser();
        var before = service.overview(actor, 10);
        assertEquals(7, before.submitted());
        assertEquals(1, before.assigned());
        assertEquals(4, before.pending());
        assertEquals(2, before.outsideDistribution());
        assertEquals(1L, before.memberLoads().get(2L));
        assertEquals(0L, before.memberLoads().getOrDefault(3L, 0L));
        assertEquals(0, count("SELECT COUNT(*) FROM audit_log"));

        var other = service.overview(actor, 20);
        assertEquals(1, other.submitted());
        assertEquals(1, other.assigned());
        assertEquals(0, other.pending());
        assertEquals(1L, other.memberLoads().get(3L));

        var result = service.distribute(actor, 10);
        assertEquals(4, result.assigned());
        var after = service.overview(actor, 10);
        assertEquals(7, after.submitted());
        assertEquals(5, after.assigned());
        assertEquals(0, after.pending());
        assertEquals(2, after.outsideDistribution());
        for (var member : result.members()) {
            assertEquals((long) member.total(), after.memberLoads().get(member.reviewerId()));
        }
        assertEquals(4, count("SELECT COUNT(*) FROM audit_log"));
    }

    @Test void overviewHandlesEmptyContestAndKeepsUnavailableReviewersVisible() throws SQLException {
        execute("INSERT INTO konkursi (id,naziv,status,kreirao_korisnik_id) VALUES (30,'C','NACRT',1)");
        var empty = service.overview(Session.getCurrentUser(), 30);
        assertEquals(0, empty.submitted());
        assertEquals(0, empty.assigned());
        assertEquals(0, empty.pending());
        assertTrue(empty.memberLoads().isEmpty());

        execute("UPDATE dodjele_prijava SET komisija_korisnik_id=4 WHERE prijava_id=1");
        execute("INSERT INTO dodjele_prijava (prijava_id,komisija_korisnik_id,dodijelio_korisnik_id) VALUES (6,2,1)");
        var overview = service.overview(Session.getCurrentUser(), 10);
        assertEquals(1, overview.assigned());
        assertEquals(1L, overview.memberLoads().get(4L));
        assertFalse(overview.memberLoads().containsKey(2L));
        assertEquals(4, overview.pending());
    }

    @Test void overviewRejectsWrongRoleAndInactiveAdmin() throws SQLException {
        var admin = Session.getCurrentUser();
        login(2, Role.KOMISIJA);
        assertThrows(SecurityException.class, () -> service.overview(Session.getCurrentUser(), 10));
        login(6, Role.STUDENT);
        assertThrows(SecurityException.class, () -> service.overview(Session.getCurrentUser(), 10));
        assertThrows(SecurityException.class, () -> service.overview(admin, 10));
        login(1, Role.ADMIN);
        execute("UPDATE korisnici SET aktivan=FALSE WHERE id=1");
        assertThrows(SecurityException.class, () -> service.overview(Session.getCurrentUser(), 10));
    }

    @Test void handlesMoreThanOneBatchWithOneActiveReviewer() throws SQLException {
        execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE korisnik_id=3");
        try (var statement = keeper.prepareStatement("INSERT INTO prijave VALUES (?,10,'PODNESENA')")) {
            for (int id = 100; id < 700; id++) {
                statement.setLong(1, id);
                statement.addBatch();
            }
            statement.executeBatch();
        }
        var result = service.distribute(Session.getCurrentUser(), 10);
        assertEquals(604, result.assigned());
        assertEquals(1, result.members().size());
        assertEquals(605, result.members().getFirst().total());
        assertEquals(604, count("SELECT COUNT(*) FROM audit_log"));
        assertEquals(0, service.distribute(Session.getCurrentUser(), 10).assigned());
    }

    @Test void rejectsInvalidCompetitionAndNoEligibleMembers() throws SQLException {
        assertThrows(IllegalArgumentException.class, () -> service.distribute(Session.getCurrentUser(), 20));
        assertThrows(IllegalArgumentException.class, () -> service.distribute(Session.getCurrentUser(), 999));
        execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE konkurs_id=10");
        assertThrows(IllegalArgumentException.class, () -> service.distribute(Session.getCurrentUser(), 10));
        assertEquals(3, count("SELECT COUNT(*) FROM dodjele_prijava"));
    }

    @Test void rejectsWrongRoleStaleSessionAndInactiveAdmin() throws SQLException {
        var admin = Session.getCurrentUser();
        login(2, Role.KOMISIJA);
        assertThrows(SecurityException.class, () -> service.distribute(Session.getCurrentUser(), 10));
        login(6, Role.STUDENT);
        assertThrows(SecurityException.class, () -> service.distribute(Session.getCurrentUser(), 10));
        assertThrows(SecurityException.class, () -> service.distribute(admin, 10));
        login(1, Role.ADMIN);
        execute("UPDATE korisnici SET aktivan=FALSE WHERE id=1");
        assertThrows(SecurityException.class, () -> service.distribute(Session.getCurrentUser(), 10));
        assertEquals(3, count("SELECT COUNT(*) FROM dodjele_prijava"));
    }

    @Test void rollsBackAllNewAssignmentsWhenAuditFails() throws SQLException {
        execute("ALTER TABLE audit_log ADD CONSTRAINT fail_audit CHECK (akcija <> 'INSERT')");
        assertThrows(SQLException.class, () -> service.distribute(Session.getCurrentUser(), 10));
        assertEquals(3, count("SELECT COUNT(*) FROM dodjele_prijava"));
        assertEquals(0, count("SELECT COUNT(*) FROM audit_log"));
    }

    @Test void concurrentRequestsDoNotDuplicateAssignments() throws Exception {
        var actor = Session.getCurrentUser();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> operation = () -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Timeout");
                return service.distribute(actor, 10).assigned();
            };
            var first = pool.submit(operation);
            var second = pool.submit(operation);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(4, first.get(15, TimeUnit.SECONDS) + second.get(15, TimeUnit.SECONDS));
        }
        assertEquals(7, count("SELECT COUNT(*) FROM dodjele_prijava"));
        assertEquals(4, count("SELECT COUNT(*) FROM audit_log"));
    }

    private void execute(String sql) throws SQLException {
        try (var statement = keeper.createStatement()) { statement.execute(sql); }
    }

    private int count(String sql) throws SQLException {
        try (var statement = keeper.createStatement(); var rows = statement.executeQuery(sql)) {
            assertTrue(rows.next());
            return rows.getInt(1);
        }
    }

    private static void login(long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setIme("Test");
        user.setPrezime("User");
        user.setKorisnickoIme("test");
        user.setEmail("test@example.invalid");
        Session.setCurrentUser(new AuthUser(user, role));
    }
}
