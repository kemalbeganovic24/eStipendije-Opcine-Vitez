package org.example.service;

import org.example.dao.ScoreDao;
import org.example.model.*;
import org.example.util.Session;
import org.example.util.DatabaseConnection;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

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
import static org.mockito.Mockito.mockStatic;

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
                    koeficijent DECIMAL(12,4), fiksni_bodovi DECIMAL(8,2), max_bodova DECIMAL(8,2),
                    aktivan BOOLEAN, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP)
                """);
        execute("""
                INSERT INTO kriteriji_bodovanja(id,konkurs_id,kategorija_id,naziv,tip_kriterija,izvor_sifra,koeficijent,max_bodova,aktivan)
                VALUES (1,20,200,'Prosjek','FORMULA','PROSJEK_OCJENA',2,20,TRUE)
                """);
        execute("""
                CREATE TABLE skale_kriterija(id BIGINT, kriterij_id BIGINT,
                    od_vrijednost DECIMAL(14,4), do_vrijednost DECIMAL(14,4), bodovi DECIMAL(8,2))
                """);
        execute("CREATE TABLE zahtjevi_dokumenata(id BIGINT, konkurs_id BIGINT)");
        execute("CREATE TABLE izvori_bodovanja(sifra VARCHAR(45), naziv VARCHAR(100), tip_vrijednosti VARCHAR(12), nacin_dobavljanja VARCHAR(12))");
        execute("INSERT INTO izvori_bodovanja VALUES ('PROSJEK_OCJENA','Prosjek','BROJ','SISTEM')");
        execute("CREATE TABLE tipovi_dokumenata(id INT, sifra VARCHAR(45), naziv VARCHAR(100))");
        execute("""
                CREATE TABLE clanovi_domacinstva(id BIGINT, prijava_id BIGINT, ime_prezime VARCHAR(100),
                    srodstvo VARCHAR(30), godina_rodjenja INT, status_clana VARCHAR(30), je_podnosilac BOOLEAN)
                """);
        execute("""
                CREATE TABLE primanja_clanova(id BIGINT, clan_domacinstva_id BIGINT,
                    vrsta_primanja VARCHAR(30), opis VARCHAR(255), mjesecni_iznos DECIMAL(12,2))
                """);
        execute("""
                CREATE TABLE cinjenice_prijave(prijava_id BIGINT, izvor_sifra VARCHAR(45), vrijednost_broj DECIMAL(14,4),
                    vrijednost_bool BOOLEAN, vrijednost_tekst VARCHAR(255), verifikovano BOOLEAN)
                """);
        execute("""
                CREATE TABLE bodovi_prijave(id BIGINT AUTO_INCREMENT PRIMARY KEY, prijava_id BIGINT, kriterij_id BIGINT,
                    ulazna_vrijednost DECIMAL(14,4), automatski_bodovi DECIMAL(8,2), korigovani_bodovi DECIMAL(8,2),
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

    @Test void scoringUsesOnlyActiveSharedAndMatchingCategoryCriteriaOfThisCompetition() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        execute("INSERT INTO kategorije_stipendija VALUES (201,20,'C',NULL,2,8,TRUE)");
        execute("""
                INSERT INTO kriteriji_bodovanja(id,konkurs_id,kategorija_id,naziv,tip_kriterija,
                    izvor_sifra,koeficijent,max_bodova,aktivan) VALUES
                (2,20,NULL,'Godina','FORMULA','GODINA_STUDIJA',2,10,TRUE),
                (3,20,201,'Druga kategorija','FORMULA','PROSJEK_OCJENA',1,10,TRUE),
                (4,20,200,'Neaktivan','FORMULA','PROSJEK_OCJENA',1,10,FALSE),
                (5,10,NULL,'Drugi konkurs','FORMULA','PROSJEK_OCJENA',1,10,TRUE)
                """);

        var items = scores.calculate(actor, 2);
        assertEquals(List.of(1L, 2L), items.stream().map(ScoreItem::getKriterijId).toList());
        assertNull(items.getLast().getUlaznaVrijednost());
        assertEquals(new BigDecimal("0.00"), items.getLast().getKonacniBodovi());

        execute("UPDATE prijave SET godina_studija_snapshot=6 WHERE id=2");
        var updated = scores.calculate(actor, 2);
        assertEquals(new BigDecimal("10.00"), updated.getLast().getKonacniBodovi());
        assertEquals(new BigDecimal("28.00"), ScoringService.total(updated));
        assertEquals(2, count("bodovi_prijave"));
    }

    @Test void onlyVerifiedFactsOfThisApplicationEarnPoints() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        execute("""
                INSERT INTO kriteriji_bodovanja(id,konkurs_id,kategorija_id,naziv,tip_kriterija,
                    izvor_sifra,koeficijent,fiksni_bodovi,max_bodova,aktivan) VALUES
                (2,20,200,'Status','DA_NE','BORACKA_KATEGORIJA',NULL,12.50,15,TRUE),
                (3,20,200,'Nagrade','FORMULA','NAGRADE',1.2345,NULL,10,TRUE)
                """);
        execute("""
                INSERT INTO cinjenice_prijave VALUES
                (3,'BORACKA_KATEGORIJA',NULL,TRUE,NULL,TRUE),
                (2,'NAGRADE',2,NULL,NULL,FALSE)
                """);
        var unverified = scores.calculate(actor, 2);
        assertEquals(new BigDecimal("18.00"), ScoringService.total(unverified));
        assertNull(unverified.getLast().getUlaznaVrijednost());

        execute("INSERT INTO cinjenice_prijave VALUES (2,'BORACKA_KATEGORIJA',NULL,TRUE,NULL,TRUE)");
        execute("UPDATE cinjenice_prijave SET verifikovano=TRUE WHERE prijava_id=2 AND izvor_sifra='NAGRADE'");
        var verified = scores.calculate(actor, 2);
        assertEquals(new BigDecimal("12.50"), verified.get(1).getKonacniBodovi());
        assertEquals(new BigDecimal("2.47"), verified.getLast().getKonacniBodovi());
        assertEquals(new BigDecimal("32.97"), ScoringService.total(verified));
    }

    @Test void incomeScaleDistinguishesMissingHouseholdFromZeroAndUsesRoundedIncomePerMember() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        execute("""
                INSERT INTO kriteriji_bodovanja(id,konkurs_id,kategorija_id,naziv,tip_kriterija,
                    izvor_sifra,koeficijent,max_bodova,aktivan) VALUES
                (2,20,200,'Članovi','FORMULA','BROJ_CLANOVA',1,10,TRUE),
                (3,20,200,'Prihod','SKALA','PRIHOD_PO_CLANU',NULL,30,TRUE)
                """);
        execute("INSERT INTO skale_kriterija VALUES (1,3,0,300,30),(2,3,300.0001,600,20)");
        var missing = scores.calculate(actor, 2).getLast();
        assertNull(missing.getUlaznaVrijednost());
        assertEquals(new BigDecimal("0.00"), missing.getKonacniBodovi());

        execute("""
                INSERT INTO clanovi_domacinstva VALUES
                (1,2,'Student','STUDENT',2004,'STUDENT_UCENIK',TRUE),
                (2,2,'Majka','MAJKA',1980,'ZAPOSLEN',FALSE)
                """);
        var noIncome = scores.calculate(actor, 2);
        assertEquals(new BigDecimal("2.00"), noIncome.get(1).getKonacniBodovi());
        assertEquals(new BigDecimal("0.0000"), noIncome.getLast().getUlaznaVrijednost());
        assertEquals(new BigDecimal("30.00"), noIncome.getLast().getKonacniBodovi());

        execute("INSERT INTO primanja_clanova VALUES (1,2,'PLATA',NULL,600.01)");
        var paid = scores.calculate(actor, 2).getLast();
        assertEquals(new BigDecimal("300.0100"), paid.getUlaznaVrijednost());
        assertEquals(new BigDecimal("20.00"), paid.getKonacniBodovi());
    }

    @Test void recalculationUpdatesAutomaticScoreButTotalsKeepTheManualCorrection() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        execute("""
                INSERT INTO kriteriji_bodovanja(id,konkurs_id,kategorija_id,naziv,tip_kriterija,
                    izvor_sifra,koeficijent,max_bodova,aktivan)
                VALUES (2,20,200,'Nagrade','FORMULA','NAGRADE',2,10,TRUE)
                """);
        execute("INSERT INTO cinjenice_prijave VALUES (2,'NAGRADE',2,NULL,NULL,TRUE)");
        var initial = scores.calculate(actor, 2).getLast();
        assertEquals(new BigDecimal("4.00"), initial.getKonacniBodovi());
        var correction = new BigDecimal("3.25");
        assertTrue(new ScoreDao().correct(database, initial.getId(), correction, "Provjera dokaza", actor.id()));

        execute("UPDATE cinjenice_prijave SET vrijednost_broj=3 WHERE prijava_id=2 AND izvor_sifra='NAGRADE'");
        var items = scores.calculate(actor, 2);
        var corrected = items.getLast();
        assertEquals(initial.getId(), corrected.getId());
        assertEquals(new BigDecimal("6.00"), corrected.getAutomatskiBodovi());
        assertTrue(corrected.isJeRucnoKorigovano());
        assertEquals(correction, corrected.getKonacniBodovi());
        assertEquals(new BigDecimal("21.25"), ScoringService.total(items));
        assertEquals(new BigDecimal("21.25"), ScoringService.totalOf(scores.lines(actor, 2)));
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

    @ParameterizedTest
    @EnumSource(value = StatusPrijave.class, names = {"DRAFT", "POVUCENA", "KONACNA"})
    void changeOfApplicationStatusAfterPreviewBlocksScoring(StatusPrijave status) throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        assertTrue(scores.view(actor, 2).canCalculate());
        execute("UPDATE prijave SET status='" + status + "' WHERE id=2");
        assertFalse(scores.view(actor, 2).canCalculate());
        assertThrows(IllegalArgumentException.class, () -> scores.calculate(actor, 2));
        assertEquals(0, count("bodovi_prijave"));
        assertEquals(0, count("audit_log"));
    }

    @Test void revokedAdminCannotUseAnOldSessionToReadOrRecalculateScores() throws SQLException {
        var admin = login(1, Role.ADMIN);
        assertTrue(scores.lines(admin, 2).isEmpty());
        execute("UPDATE korisnici SET uloga_id=3 WHERE id=1");
        assertThrows(SecurityException.class, () -> scores.view(admin, 2));
        assertThrows(SecurityException.class, () -> scores.calculate(admin, 2));
        assertEquals(0, count("bodovi_prijave"));
        assertEquals(0, count("audit_log"));
    }

    @Test void scoringRequiresCurrentSessionActiveMembershipAndAssignedApplication() throws SQLException {
        var previous = login(7, Role.KOMISIJA);
        var actor = login(7, Role.KOMISIJA);
        assertThrows(SecurityException.class, () -> scores.calculate(previous, 2));
        assertThrows(IllegalArgumentException.class, () -> scores.calculate(actor, 0));
        assertThrows(SecurityException.class, () -> scores.calculate(actor, 999));
        execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE konkurs_id=20 AND korisnik_id=7");
        assertThrows(SecurityException.class, () -> scores.calculate(actor, 2));
        execute("UPDATE clanovi_komisije_konkursa SET aktivan=TRUE WHERE konkurs_id=20 AND korisnik_id=7");
        execute("UPDATE dodjele_prijava SET status='OTKAZANA' WHERE prijava_id=2");
        assertThrows(SecurityException.class, () -> scores.calculate(actor, 2));
        assertEquals(0, count("bodovi_prijave"));
        assertEquals(0, count("audit_log"));
    }

    @Test void failedAuditRollsBackRecalculationAndNewScoreTogether() throws SQLException {
        var actor = login(7, Role.KOMISIJA);
        scores.calculate(actor, 2);
        execute("UPDATE prijave SET prosjek_ocjena_snapshot=8 WHERE id=2");
        execute("""
                INSERT INTO kriteriji_bodovanja(id,konkurs_id,kategorija_id,naziv,tip_kriterija,
                    izvor_sifra,koeficijent,max_bodova,aktivan)
                VALUES (2,20,200,'Godina','FORMULA','GODINA_STUDIJA',2,10,TRUE)
                """);
        execute("ALTER TABLE audit_log ADD UNIQUE (entitet, entitet_id)");
        var error = assertThrows(SQLException.class, () -> scores.calculate(actor, 2));
        assertEquals("23505", error.getSQLState());
        assertEquals(1, count("audit_log"));
        assertEquals(1, count("bodovi_prijave"));
        assertEquals(new BigDecimal("18.00"), ScoringService.totalOf(scores.lines(actor, 2)));
    }

    @Test void combinedFiltersRespectAssignmentAndMembershipEvenWithMatchingProtocols() throws SQLException {
        execute("UPDATE prijave SET broj_protokola='AB-' || id");
        execute("UPDATE prijave SET status='U_PROVJERI' WHERE id=4");
        var lists = new ApplicationListService();
        String url = database.getMetaData().getURL() + ";MODE=MySQL";
        try (var connections = mockStatic(DatabaseConnection.class)) {
            connections.when(DatabaseConnection::getConnection).thenAnswer(call -> DriverManager.getConnection(url));
            var admin = login(1, Role.ADMIN);
            assertEquals(List.of(3L, 2L), lists.findFiltered(admin, 20L, PODNESENA, "  ab-  ")
                    .stream().map(Application::getId).toList());
            execute("UPDATE korisnici SET aktivan=FALSE WHERE id=1");
            assertThrows(SecurityException.class, () -> lists.findFiltered(admin, null, null, null));

            var actor = login(7, Role.KOMISIJA);
            assertEquals(List.of(2L), lists.findAssignedFiltered(actor, 20L, PODNESENA, "  Ab- ")
                    .stream().map(Application::getId).toList());
            assertTrue(lists.findAssignedFiltered(actor, null, null, "AB-3").isEmpty());
            assertEquals(List.of(4L, 2L, 1L), lists.findAssignedFiltered(actor, null, null, " ")
                    .stream().map(Application::getId).toList());
            assertThrows(IllegalArgumentException.class, () -> lists.findAssignedFiltered(actor, 0L, null, null));
            execute("UPDATE dodjele_prijava SET status='OTKAZANA' WHERE prijava_id=1");
            assertEquals(List.of(20L), lists.listAssignedCompetitions(actor).stream().map(Konkurs::getId).toList());
            execute("UPDATE clanovi_komisije_konkursa SET aktivan=FALSE WHERE konkurs_id=20 AND korisnik_id=7");
            assertTrue(lists.listAssignedCompetitions(actor).isEmpty());
            assertTrue(lists.findAssignedFiltered(actor, null, null, null).isEmpty());
            var student = login(9, Role.STUDENT);
            assertThrows(SecurityException.class, () -> lists.findAssignedFiltered(student, null, null, null));
        }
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
