package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StudentApplicationResultsTest {
    private Connection db;
    private ApplicationService service;
    private SessionUser student;

    @BeforeEach void setup() throws SQLException {
        String url = "jdbc:h2:mem:ves122_" + UUID.randomUUID() + ";MODE=MySQL";
        db = DriverManager.getConnection(url);
        service = new ApplicationService(() -> DriverManager.getConnection(url), Path.of("."));
        execute("""
                CREATE TABLE uloge (id INT PRIMARY KEY, sifra VARCHAR);
                CREATE TABLE korisnici (id BIGINT PRIMARY KEY, uloga_id INT, aktivan BOOLEAN, lozinka_hash VARCHAR);
                CREATE TABLE studenti (id BIGINT PRIMARY KEY, korisnik_id BIGINT);
                CREATE TABLE konkursi (id BIGINT PRIMARY KEY, naziv VARCHAR, akademska_godina VARCHAR);
                CREATE TABLE kategorije_stipendija (id BIGINT PRIMARY KEY, naziv VARCHAR);
                CREATE TABLE prijave (id BIGINT PRIMARY KEY, student_id BIGINT, konkurs_id BIGINT,
                    kategorija_id BIGINT, broj_protokola VARCHAR, vrijeme_zaprimanja TIMESTAMP, status VARCHAR);
                CREATE TABLE rang_liste (id BIGINT PRIMARY KEY, kategorija_id BIGINT, tip_liste VARCHAR,
                    status VARCHAR, verzija_broj INT, datum_objave TIMESTAMP);
                CREATE TABLE rang_lista_stavke (rang_lista_id BIGINT, prijava_id BIGINT, pozicija INT,
                    ukupno_bodova DECIMAL(10,2), status_stipendije VARCHAR);
                INSERT INTO uloge VALUES (1,'STUDENT'), (2,'ADMIN');
                INSERT INTO korisnici VALUES (1,1,TRUE,'test'), (2,1,TRUE,'test'), (3,1,TRUE,'test');
                INSERT INTO studenti VALUES (11,1), (12,2);
                INSERT INTO konkursi VALUES (20,'Stipendije','2025/2026'), (21,'Sport','2026/2027');
                INSERT INTO kategorije_stipendija VALUES (30,'Uspjeh'), (31,'Sportisti');
                INSERT INTO prijave VALUES (41,11,20,30,'P-41','2025-11-01 09:30:00','BODOVANA'),
                    (42,12,20,30,'P-42','2025-11-02 09:30:00','BODOVANA'), (43,11,21,31,NULL,NULL,'DRAFT');
                INSERT INTO rang_liste VALUES (51,30,'PRELIMINARNA','POTVRDJENA',1,NULL),
                    (52,30,'KONACNA','NACRT',2,NULL);
                INSERT INTO rang_lista_stavke VALUES (51,41,2,55.50,'ISPOD_CRTE'), (51,42,1,70,'OSTVARIO'),
                    (52,41,1,75.25,'OSTVARIO'), (52,42,2,70,'ISPOD_CRTE');
                """);
        student = login(1, Role.STUDENT);
    }

    @AfterEach void cleanup() throws SQLException {
        Session.clear();
        if (db != null) db.close();
    }

    @Test void onlyOwnStatusesAreVisibleBeforePublication() throws SQLException {
        var rows = service.myResults(student);
        assertEquals(2, rows.size());
        var draft = rows.getFirst();
        assertEquals(StatusPrijave.DRAFT, draft.status());
        assertEquals("2026/2027", draft.academicYear());
        assertNull(draft.protocol());
        assertNull(draft.list());
        var submitted = rows.getLast();
        assertEquals("P-41", submitted.protocol());
        assertEquals("Uspjeh", submitted.category());
        assertEquals(StatusPrijave.BODOVANA, submitted.status());
        assertNull(submitted.list());
        assertTrue(service.myResults(login(3, Role.STUDENT)).isEmpty());
    }

    @Test void refreshUsesOwnPublishedSnapshotAndPrefersFinalList() throws SQLException {
        execute("UPDATE rang_liste SET status='OBJAVLJENA', datum_objave=CURRENT_TIMESTAMP WHERE id=51");
        var first = service.myResults(student).getLast().list();
        assertFalse(first.finalList());
        assertEquals(2, first.position());
        assertEquals(new BigDecimal("55.50"), first.total());
        assertEquals("ISPOD_CRTE", first.scholarshipStatus());
        execute("""
                UPDATE prijave SET status='ODOBRENA' WHERE id=41;
                UPDATE rang_liste SET status='OBJAVLJENA', datum_objave=CURRENT_TIMESTAMP WHERE id=52;
                INSERT INTO rang_liste VALUES (53,30,'PRELIMINARNA','OBJAVLJENA',3,CURRENT_TIMESTAMP);
                """);
        var updated = service.myResults(student).getLast();
        assertEquals(StatusPrijave.ODOBRENA, updated.status());
        assertTrue(updated.list().finalList());
        assertEquals(2, updated.list().version());
        assertEquals(1, updated.list().position());
        assertEquals(new BigDecimal("75.25"), updated.list().total());
        assertEquals("OSTVARIO", updated.list().scholarshipStatus());
        var other = service.myResults(login(2, Role.STUDENT));
        assertEquals(1, other.size());
        assertEquals("P-42", other.getFirst().protocol());
        assertEquals(2, other.getFirst().list().position());
    }

    @Test void newerVersionWithoutStudentDoesNotShowOldOrOtherStudentsResult() throws SQLException {
        execute("""
                UPDATE rang_liste SET status='OBJAVLJENA', datum_objave=CURRENT_TIMESTAMP;
                INSERT INTO rang_liste VALUES (53,30,'KONACNA','OBJAVLJENA',3,CURRENT_TIMESTAMP);
                INSERT INTO rang_lista_stavke VALUES (53,42,1,70,'OSTVARIO');
                """);
        var list = service.myResults(student).getLast().list();
        assertEquals(3, list.version());
        assertNull(list.position());
        assertNull(list.total());
        assertNull(list.scholarshipStatus());
    }

    @Test void rejectsStaleSessionsOtherRolesAndAccountChanges() throws SQLException {
        execute("UPDATE korisnici SET aktivan=FALSE WHERE id=1");
        assertThrows(SecurityException.class, () -> service.myResults(student));
        execute("UPDATE korisnici SET aktivan=TRUE, uloga_id=2 WHERE id=1");
        assertThrows(SecurityException.class, () -> service.myResults(student));
        execute("UPDATE korisnici SET uloga_id=1 WHERE id=1");
        login(2, Role.STUDENT);
        assertThrows(SecurityException.class, () -> service.myResults(student));
        assertThrows(SecurityException.class, () -> service.myResults(login(1, Role.ADMIN)));
        assertThrows(SecurityException.class, () -> service.myResults(login(1, Role.KOMISIJA)));
    }

    private void execute(String sql) throws SQLException {
        try (var statement = db.createStatement()) {
            statement.execute(sql);
        }
    }

    private SessionUser login(long id, Role role) {
        var user = new User(1, "Test", "Student", "student" + id, null, null, true);
        user.setId(id);
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }
}
