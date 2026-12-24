package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.dao.CompetitionDao;
import org.example.model.Application;
import org.example.model.Konkurs;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.StatusPrijave;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CommitteeApplicationReviewTest {
    @AfterEach void clearSession() { Session.clear(); }

    @Test void scopedListAndCompetitionFiltersNeverReturnOtherAssignments() throws Exception {
        try (var c = DriverManager.getConnection("jdbc:h2:mem:ves138_" + UUID.randomUUID() + ";MODE=MySQL");
             var s = c.createStatement()) {
            s.execute("""
                    CREATE TABLE prijave (id BIGINT PRIMARY KEY, student_id BIGINT, konkurs_id BIGINT,
                      kategorija_id BIGINT, fakultet_snapshot VARCHAR(255), univerzitet_snapshot VARCHAR(255),
                      smjer_snapshot VARCHAR(255), ciklus_studija_snapshot VARCHAR(5), godina_studija_snapshot INT,
                      prosjek_ocjena_snapshot DECIMAL(4,2), broj_protokola VARCHAR(50), vrijeme_zaprimanja TIMESTAMP,
                      status VARCHAR(30), napomena VARCHAR(255), kreiran_at TIMESTAMP, azuriran_at TIMESTAMP)
                    """);
            s.execute("""
                    INSERT INTO prijave (id,student_id,konkurs_id,kategorija_id,broj_protokola,status)
                    VALUES (1,1,10,1,'P-001','PODNESENA'),(2,2,10,1,'P-002','U_PROVJERI'),
                           (3,3,20,1,'P-003','PODNESENA'),(4,4,10,1,'P-004','PODNESENA'),
                           (5,5,10,1,'P-005','PODNESENA')
                    """);
            s.execute("CREATE TABLE dodjele_prijava (id BIGINT PRIMARY KEY, prijava_id BIGINT, komisija_korisnik_id BIGINT, status VARCHAR(30))");
            s.execute("INSERT INTO dodjele_prijava VALUES (1,1,7,'DODIJELJENA'),(2,2,8,'DODIJELJENA'),(3,3,7,'U_OBRADI'),(4,4,7,'OTKAZANA'),(5,5,7,'ZAVRSENA')");
            s.execute("CREATE TABLE clanovi_komisije_konkursa (konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN)");
            s.execute("INSERT INTO clanovi_komisije_konkursa VALUES (10,7,TRUE),(10,8,TRUE),(20,7,FALSE)");
            s.execute("""
                    CREATE TABLE konkursi (id BIGINT PRIMARY KEY,naziv VARCHAR(255),akademska_godina VARCHAR(20),
                      opis VARCHAR(255),ukupan_budzet DECIMAL(12,2),broj_stipendija BIGINT,datum_od TIMESTAMP,
                      datum_do TIMESTAMP,rok_dopune TIMESTAMP,rok_zalbi TIMESTAMP,status VARCHAR(30),
                      kreirao_korisnik_id BIGINT,izmijenio_korisnik_id BIGINT,kreiran_at TIMESTAMP,azuriran_at TIMESTAMP)
                    """);
            s.execute("INSERT INTO konkursi (id,naziv,status,kreirao_korisnik_id) VALUES (10,'Konkurs A','ZATVOREN',1),(20,'Konkurs B','ZATVOREN',1)");
            var dao = new ApplicationDao();
            assertEquals(List.of(5L, 1L), dao.findAssignedFiltered(c, 7, null, null, "").stream().map(Application::getId).toList());
            assertEquals(List.of(1L), dao.findAssignedFiltered(c, 7, 10L, StatusPrijave.PODNESENA, "p-001").stream().map(Application::getId).toList());
            assertTrue(dao.findAssignedFiltered(c, 7, 20L, null, "").isEmpty());
            assertTrue(dao.findAssignedFiltered(c, 7, null, null, "P-002").isEmpty());
            assertEquals(List.of(10L), new CompetitionDao().findAssignedCompetitions(c, 7).stream().map(Konkurs::getId).toList());
            assertEquals(5, dao.findAll(c).size());
        }
    }

    @Test void studentCannotCallCommitteeServices() {
        User user = new User();
        user.setId(9L);
        user.setIme("Test");
        user.setPrezime("Student");
        user.setKorisnickoIme("test");
        user.setEmail("test@example.com");
        Session.setCurrentUser(new AuthUser(user, Role.STUDENT));
        var actor = Session.getCurrentUser();
        assertThrows(SecurityException.class, () -> new ApplicationListService().findAssignedFiltered(actor, null, null, ""));
        assertThrows(SecurityException.class, () -> new ApplicationListService().listAssignedCompetitions(actor));
        assertThrows(SecurityException.class, () -> new ApplicationDetailsService().getAssignedDetails(actor, 1));
    }
}
