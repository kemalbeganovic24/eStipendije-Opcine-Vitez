package org.example.service;

import org.example.model.*;
import org.example.util.Session;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.example.model.StatusKonkursa.*;
import static org.example.model.StatusDodjele.*;
import static org.example.model.StatusPrijave.*;
import static org.junit.jupiter.api.Assertions.*;

class CommitteeCompetitionAccessTest {
    private Connection database;
    private CommitteeCompetitionService read;
    private ScoringService scores;
    private RankingService rankings;

    @BeforeEach void setup() throws SQLException {
        String url = "jdbc:h2:mem:ves105_" + UUID.randomUUID() + ";MODE=MySQL";
        database = DriverManager.getConnection(url);
        read = new CommitteeCompetitionService(() -> DriverManager.getConnection(url));
        scores = new ScoringService(() -> DriverManager.getConnection(url));
        rankings = new RankingService(() -> DriverManager.getConnection(url));

        execute("CREATE TABLE uloge(id BIGINT PRIMARY KEY, sifra VARCHAR(30) UNIQUE)");
        execute("INSERT INTO uloge VALUES (1,'ADMIN'),(2,'KOMISIJA'),(3,'STUDENT')");
        execute("""
                CREATE TABLE korisnici(id BIGINT PRIMARY KEY, uloga_id BIGINT, aktivan BOOLEAN,
                    lozinka_hash VARCHAR(255), ime VARCHAR(100), prezime VARCHAR(100), korisnicko_ime VARCHAR(100))
                """);
        execute("INSERT INTO korisnici VALUES (7,2,TRUE,'test','A','A','a'),(8,2,TRUE,'test','B','B','b'),(1,1,TRUE,'test','Admin','A','admin')");
        execute("""
                CREATE TABLE konkursi(id BIGINT PRIMARY KEY, naziv VARCHAR(255), akademska_godina VARCHAR(20),
                  opis VARCHAR(255), ukupan_budzet DECIMAL(12,2), broj_stipendija BIGINT, datum_od TIMESTAMP,
                  datum_do TIMESTAMP, rok_dopune TIMESTAMP, rok_zalbi TIMESTAMP, status VARCHAR(30),
                  kreirao_korisnik_id BIGINT, izmijenio_korisnik_id BIGINT, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP)
                """);
        execute("""
                INSERT INTO konkursi(id,naziv,akademska_godina,status,kreirao_korisnik_id) VALUES
                    (10,'Otvoren','2026/2027','OTVOREN',1),(20,'Zatvoren','2026/2027','ZATVOREN',1),
                    (30,'Tuđi','2026/2027','ZATVOREN',1),(40,'Nacrt','2027/2028','NACRT',1),
                    (50,'Objavljen','2025/2026','OBJAVLJEN',1),(60,'Arhiviran','2024/2025','ARHIVIRAN',1)
                """);
        execute("""
                CREATE TABLE clanovi_komisije_konkursa(konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN,
                    imenovan_at TIMESTAMP, PRIMARY KEY(konkurs_id,korisnik_id))
                """);
        execute("""
                INSERT INTO clanovi_komisije_konkursa VALUES
                    (10,7,TRUE,NULL),(20,7,TRUE,NULL),(20,8,TRUE,NULL),(30,7,FALSE,NULL),
                    (30,8,TRUE,NULL),(40,7,TRUE,NULL),(50,7,TRUE,NULL),(60,7,TRUE,NULL)
                """);
        execute("""
                CREATE TABLE prijave(id BIGINT PRIMARY KEY, student_id BIGINT, konkurs_id BIGINT,
                    kategorija_id BIGINT, fakultet_snapshot VARCHAR(255), univerzitet_snapshot VARCHAR(255),
                    smjer_snapshot VARCHAR(255), ciklus_studija_snapshot VARCHAR(5), godina_studija_snapshot INT,
                    prosjek_ocjena_snapshot DECIMAL(4,2), broj_protokola VARCHAR(50), vrijeme_zaprimanja TIMESTAMP,
                    status VARCHAR(30), napomena VARCHAR(255), kreiran_at TIMESTAMP, azuriran_at TIMESTAMP)
                """);
        // A deliberately assigned open-contest fixture checks the service even if an old assignment exists.
        execute("""
                INSERT INTO prijave(id,student_id,konkurs_id,kategorija_id,prosjek_ocjena_snapshot,status)
                VALUES (1,101,10,100,8.5,'PODNESENA'),(2,102,20,200,9,'PODNESENA'),
                       (3,103,20,200,8,'PODNESENA'),(4,104,20,200,8,'PODNESENA')
                """);
        execute("""
                CREATE TABLE dodjele_prijava(id BIGINT PRIMARY KEY, prijava_id BIGINT UNIQUE,
                    komisija_korisnik_id BIGINT, dodijelio_korisnik_id BIGINT, status VARCHAR(30),
                    dodijeljeno_at TIMESTAMP, zavrseno_at TIMESTAMP, napomena VARCHAR(255))
                """);
        execute("""
                INSERT INTO dodjele_prijava(id,prijava_id,komisija_korisnik_id,dodijelio_korisnik_id,status)
                VALUES (1,1,7,1,'DODIJELJENA'),(2,2,7,1,'U_OBRADI'),(3,3,8,1,'DODIJELJENA'),(4,4,7,1,'ZAVRSENA')
                """);
        execute("""
                CREATE TABLE kategorije_stipendija(id BIGINT PRIMARY KEY, konkurs_id BIGINT, naziv VARCHAR(100),
                    opis VARCHAR(255), kvota_stipendija BIGINT, min_prosjek DECIMAL(4,2), aktivna BOOLEAN)
                """);
        execute("INSERT INTO kategorije_stipendija VALUES (100,10,'A',NULL,2,8,TRUE),(200,20,'B',NULL,2,8,TRUE)");
        execute("""
                CREATE TABLE kriteriji_bodovanja(id BIGINT PRIMARY KEY, konkurs_id BIGINT, kategorija_id BIGINT,
                    naziv VARCHAR(100), opis VARCHAR(255), tip_kriterija VARCHAR(30), izvor_sifra VARCHAR(45),
                    koeficijent DECIMAL(10,2), fiksni_bodovi DECIMAL(8,2), max_bodova DECIMAL(8,2),
                    aktivan BOOLEAN, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP)
                """);
        execute("""
                INSERT INTO kriteriji_bodovanja(id,konkurs_id,kategorija_id,naziv,tip_kriterija,izvor_sifra,koeficijent,max_bodova,aktivan)
                VALUES (1,20,200,'Prosjek','FORMULA','PROSJEK_OCJENA',2,20,TRUE)
                """);
        execute("CREATE TABLE skale_kriterija(id BIGINT, kriterij_id BIGINT, od_vrijednost DECIMAL, do_vrijednost DECIMAL, bodovi DECIMAL)");
        execute("CREATE TABLE zahtjevi_dokumenata(id BIGINT, konkurs_id BIGINT)");
        execute("CREATE TABLE izvori_bodovanja(sifra VARCHAR(45), naziv VARCHAR(100), tip_vrijednosti VARCHAR(12), nacin_dobavljanja VARCHAR(12))");
        execute("INSERT INTO izvori_bodovanja VALUES ('PROSJEK_OCJENA','Prosjek','BROJ','SISTEM')");
        execute("CREATE TABLE tipovi_dokumenata(id INT, sifra VARCHAR(45), naziv VARCHAR(100))");
        execute("CREATE TABLE clanovi_domacinstva(id BIGINT, prijava_id BIGINT, je_podnosilac BOOLEAN)");
        execute("CREATE TABLE primanja_clanova(id BIGINT, clan_domacinstva_id BIGINT)");
        execute("""
                CREATE TABLE cinjenice_prijave(prijava_id BIGINT, izvor_sifra VARCHAR(45), vrijednost_broj DECIMAL,
                    vrijednost_bool BOOLEAN, vrijednost_tekst VARCHAR(255), verifikovano BOOLEAN)
                """);
        execute("""
                CREATE TABLE bodovi_prijave(id BIGINT AUTO_INCREMENT PRIMARY KEY, prijava_id BIGINT, kriterij_id BIGINT,
                    ulazna_vrijednost DECIMAL(10,2), automatski_bodovi DECIMAL(8,2), korigovani_bodovi DECIMAL(8,2),
                    konacni_bodovi DECIMAL(8,2), je_rucno_korigovano BOOLEAN DEFAULT FALSE,
                    obrazlozenje_korekcije VARCHAR(255), korigovao_korisnik_id BIGINT, korigovano_at TIMESTAMP,
                    kreiran_at TIMESTAMP, azuriran_at TIMESTAMP, UNIQUE(prijava_id,kriterij_id))
                """);
        execute("CREATE TABLE audit_log(korisnik_id BIGINT, akcija VARCHAR(30), entitet VARCHAR(50), entitet_id BIGINT, opis VARCHAR(255))");
    }

    @AfterEach void cleanup() throws SQLException {
        Session.clear();
        if (database != null) database.close();
    }

    @Test void appointedMemberCanReadOpenBeforeDistributionAndClosedButNotDraftOrOther() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        var ids = read.list(actor).stream().map(Konkurs::getId).sorted().toList();
        assertEquals(List.of(10L,20L,50L,60L), ids);
        assertEquals(OTVOREN, read.details(actor, 10).competition().getStatus());
        var closed = read.details(actor, 20);
        assertEquals(ZATVOREN, closed.competition().getStatus());
        assertEquals("B", closed.categories().getFirst().getNaziv());
        assertEquals("Prosjek", closed.criteria().getFirst().getNaziv());
        assertThrows(SecurityException.class, () -> read.details(actor, 30));
        assertThrows(SecurityException.class, () -> read.details(actor, 40));
        execute("DELETE FROM dodjele_prijava WHERE prijava_id=1");
        assertEquals(OTVOREN, read.details(actor, 10).competition().getStatus());
        execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE konkurs_id=10 AND korisnik_id=7");
        assertThrows(SecurityException.class, () -> read.details(actor, 10));
    }

    @Test void configurationMutationsRejectCommitteeBeforeDatabase() {
        login(7, Role.KOMISIJA);
        var adminService = new KonkursService();
        assertThrows(SecurityException.class, () -> adminService.createCompetition(null));
        assertThrows(SecurityException.class, () -> adminService.updateCompetition(10, null));
        assertThrows(SecurityException.class, () -> adminService.deleteCompetition(10));
        assertThrows(SecurityException.class, () -> adminService.changeStatus(10, ZATVOREN));
        assertThrows(SecurityException.class, () -> adminService.addCategory(10, null));
        assertThrows(SecurityException.class, () -> adminService.addCriterion(10, null));
        assertThrows(SecurityException.class, () -> adminService.addRequirement(10, null));
        assertThrows(SecurityException.class, () -> adminService.addScaleBand(1, "0", "1", "1"));
        assertThrows(SecurityException.class, () -> adminService.appointCommitteeMember(10, 8));
        assertThrows(SecurityException.class, () -> adminService.removeCommitteeMember(10, 8));
    }

    @Test void openCanReadButCannotCalculateOrGenerateRanking() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        assertFalse(scores.view(actor, 1).canCalculate());
        assertTrue(scores.lines(actor, 1).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> scores.calculate(actor, 1));
        assertThrows(IllegalArgumentException.class, () -> rankings.generate(actor, 100, RankingService.ListType.PRELIMINARNA));
        assertEquals(0, count("bodovi_prijave"));
        assertEquals(0, count("audit_log"));
    }

    @Test void closedOwnAssignmentCalculatesAndAuditsButForeignOrFinishedCannot() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        assertTrue(scores.view(actor, 2).canCalculate());
        assertEquals(0, new BigDecimal("18.00").compareTo(scores.calculate(actor, 2).getFirst().getKonacniBodovi()));
        assertEquals(1, count("bodovi_prijave"));
        assertEquals(1, count("audit_log"));
        assertEquals(1, scores.lines(actor, 2).size());
        assertThrows(SecurityException.class, () -> scores.lines(actor, 3));
        assertThrows(SecurityException.class, () -> scores.calculate(actor, 3));
        assertFalse(scores.view(actor, 4).canCalculate());
        assertThrows(SecurityException.class, () -> scores.calculate(actor, 4));
        assertEquals(1, count("bodovi_prijave"));
    }

    @Test void changedPhaseOrRevokedAssignmentIsRecheckedOnWrite() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        assertTrue(scores.view(actor, 2).canCalculate());
        execute("UPDATE konkursi SET status='OBJAVLJEN' WHERE id=20");
        assertFalse(scores.view(actor, 2).canCalculate());
        assertThrows(IllegalArgumentException.class, () -> scores.calculate(actor, 2));
        execute("UPDATE konkursi SET status='ZATVOREN' WHERE id=20");
        execute("UPDATE dodjele_prijava SET komisija_korisnik_id=8 WHERE prijava_id=2");
        assertThrows(SecurityException.class, () -> scores.calculate(actor, 2));
        assertThrows(SecurityException.class, () -> scores.view(actor, 2));
        assertEquals(0, count("audit_log"));
    }

    @Test void inactiveOrWrongRoleOrStaleSessionDenied() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        execute("UPDATE korisnici SET aktivan=FALSE WHERE id=7");
        assertThrows(SecurityException.class, () -> read.list(actor));
        assertThrows(SecurityException.class, () -> scores.calculate(actor, 2));
        execute("UPDATE korisnici SET aktivan=TRUE, uloga_id=3 WHERE id=7");
        assertThrows(SecurityException.class, () -> read.details(actor, 10));
        assertThrows(SecurityException.class, () -> scores.view(actor, 2));
        var student = login(9, Role.STUDENT);
        assertThrows(SecurityException.class, () -> read.list(student));
        assertThrows(SecurityException.class, () -> scores.calculate(student, 2));
        assertThrows(SecurityException.class, () -> read.list(actor));
        assertThrows(SecurityException.class, () -> read.list(null));
    }

    @Test void phasePolicyOnlyAllowsClosedAndUnfinishedOwnWork() {
        for (var status : StatusKonkursa.values()) {
            assertEquals(status == ZATVOREN, CommitteeWorkPolicy.canWrite(status));
            assertEquals(status == ZATVOREN || status == OBJAVLJEN, CommitteeWorkPolicy.canGenerateRanking(status));
            assertEquals(status == ZATVOREN, CommitteeWorkPolicy.canScore(status, DODIJELJENA, PODNESENA));
        }
        assertFalse(CommitteeWorkPolicy.canScore(ZATVOREN, ZAVRSENA, PODNESENA));
        assertFalse(CommitteeWorkPolicy.canScore(ZATVOREN, OTKAZANA, PODNESENA));
        assertFalse(CommitteeWorkPolicy.canScore(ZATVOREN, U_OBRADI, KONACNA));
        assertFalse(CommitteeWorkPolicy.canScore(ZATVOREN, U_OBRADI, POVUCENA));
        assertFalse(CommitteeWorkPolicy.canScore(ZATVOREN, U_OBRADI, DRAFT));
    }

    private long count(String table) throws SQLException {
        try (var statement = database.createStatement(); var rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private void execute(String sql) throws SQLException {
        try (var statement = database.createStatement()) { statement.execute(sql); }
    }

    private static SessionUser login(long id, Role role) {
        var user = new User(2, "Test", "Korisnik", "test." + id, null, null, true);
        user.setId(id);
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }
}
