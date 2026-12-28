package org.example.service;

import org.example.dao.*;
import org.example.model.AuthUser;
import org.example.model.Kategorija;
import org.example.model.RequiredDocument;
import org.example.model.OdnosiSeNa;
import org.example.model.PredlozakKategorije;
import org.example.model.Role;
import org.example.model.TipKriterija;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class KonkursCategoryTest {
    private Connection database;
    private KonkursService service;

    @BeforeEach
    void setUp() throws SQLException {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL";
        database = DriverManager.getConnection(url);
        try (var sql = database.createStatement()) {
            sql.execute("""
                    CREATE TABLE konkursi (id BIGINT PRIMARY KEY, naziv VARCHAR, akademska_godina VARCHAR,
                        opis VARCHAR, ukupan_budzet DECIMAL, broj_stipendija INT, datum_od TIMESTAMP,
                        datum_do TIMESTAMP, rok_dopune TIMESTAMP, rok_zalbi TIMESTAMP, status VARCHAR,
                        kreirao_korisnik_id BIGINT, izmijenio_korisnik_id BIGINT, kreiran_at TIMESTAMP,
                        azuriran_at TIMESTAMP)
                    """);
            sql.execute("INSERT INTO konkursi (id, broj_stipendija, status) VALUES (1, 7, 'NACRT'), (2, 7, 'OTVOREN')");
            sql.execute("""
                    CREATE TABLE kategorije_stipendija (id BIGINT AUTO_INCREMENT PRIMARY KEY, konkurs_id BIGINT,
                        naziv VARCHAR(150), opis VARCHAR, kvota_stipendija INT, min_prosjek DECIMAL(4,2),
                        aktivna BOOLEAN, UNIQUE(konkurs_id, naziv))
                    """);
            sql.execute("""
                    CREATE TABLE tipovi_dokumenata (id INT AUTO_INCREMENT PRIMARY KEY,
                        sifra VARCHAR(50) UNIQUE, naziv VARCHAR(255))
                    """);
            sql.execute("""
                    CREATE TABLE zahtjevi_dokumenata (id BIGINT AUTO_INCREMENT PRIMARY KEY, konkurs_id BIGINT,
                        kategorija_id BIGINT, tip_dokumenta_id INT, obavezan BOOLEAN, godina_od INT, godina_do INT,
                        ciklus_studija VARCHAR, maksimalno_bajta BIGINT, odnosi_se_na VARCHAR, napomena VARCHAR(255),
                        aktivan BOOLEAN)
                    """);
            sql.execute("""
                    CREATE TABLE audit_log (korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR,
                        entitet_id BIGINT, opis VARCHAR)
                    """);
        }
        service = new KonkursService(new CompetitionDao(), new CategoryDao(), new CriterionDao(), new ScaleDao(),
                new DocumentDao(), new CommitteeDao(), new ReferenceDao(), new UserDao(), new AuditDao(),
                () -> DriverManager.getConnection(url));
        User admin = new User(1, "Test", "Admin", "test.admin", null, null, true);
        admin.setId(1L);
        Session.setCurrentUser(new AuthUser(admin, Role.ADMIN));
    }

    @AfterEach
    void tearDown() throws SQLException {
        Session.clear();
        database.close();
    }

    @Test
    void scaleMaximumMustCoverEveryExistingBand() throws SQLException {
        try (var sql = database.createStatement()) {
            sql.execute("""
                    CREATE TABLE izvori_bodovanja (sifra VARCHAR, naziv VARCHAR, tip_vrijednosti VARCHAR,
                        nacin_dobavljanja VARCHAR)
                    """);
            sql.execute("INSERT INTO izvori_bodovanja VALUES ('PROSJEK_OCJENA','Prosjek','BROJ','SISTEM')");
            sql.execute("""
                    CREATE TABLE kriteriji_bodovanja (id BIGINT AUTO_INCREMENT PRIMARY KEY, konkurs_id BIGINT,
                        kategorija_id BIGINT, naziv VARCHAR, opis VARCHAR, tip_kriterija VARCHAR, izvor_sifra VARCHAR,
                        koeficijent DECIMAL, fiksni_bodovi DECIMAL, max_bodova DECIMAL(8,2), aktivan BOOLEAN,
                        kreiran_at TIMESTAMP, azuriran_at TIMESTAMP)
                    """);
            sql.execute("""
                    CREATE TABLE skale_kriterija (id BIGINT AUTO_INCREMENT PRIMARY KEY, kriterij_id BIGINT,
                        od_vrijednost DECIMAL, do_vrijednost DECIMAL, bodovi DECIMAL(8,2))
                    """);
        }
        long id = service.addCriterion(1, scale("30"));
        long top = service.addScaleBand(id, "6", "7", "25,50");
        service.addScaleBand(id, "8", "9", "10");
        var error = assertThrows(IllegalArgumentException.class, () -> service.updateCriterion(id, scale("15")));
        assertTrue(error.getMessage().contains("25,5"));
        assertEquals("30.00", new CriterionDao().findById(database, id).orElseThrow().getMaxBodova().toPlainString());
        assertEquals(2, service.listScaleBands(id).size());
        service.updateCriterion(id, scale("25,50"));
        service.updateCriterion(id, scale("35"));
        service.deleteScaleBand(id, top);
        service.updateCriterion(id, scale("15"));
        assertEquals("15.00", new CriterionDao().findById(database, id).orElseThrow().getMaxBodova().toPlainString());
    }

    private static KonkursInputs.Criterion scale(String maximum) {
        return new KonkursInputs.Criterion(null, "Prosjek", "", TipKriterija.SKALA, "PROSJEK_OCJENA",
                "", "", maximum, true);
    }

    @Test
    void importsEachDocumentMatrixAndReusesTypes() throws SQLException {
        int[] mandatory = {5, 5, 6, 7, 5, 5, 6};
        int[] conditional = {0, 0, 0, 0, 2, 2, 5};
        for (var template : PredlozakKategorije.values()) {
            long id = service.addCategory(1, new KonkursInputs.Category(template.naziv(), "", "1", "", true));
            service.applyDocumentTemplate(1, id, template);
            var rows = service.listRequirements(1).stream().filter(r -> r.getKategorijaId() == id).toList();
            assertEquals(mandatory[template.ordinal()], rows.stream().filter(RequiredDocument::isObavezan).count());
            assertEquals(conditional[template.ordinal()], rows.stream().filter(RequiredDocument::isUslovan).count());
            assertEquals(template == PredlozakKategorije.C ? 1 : 0,
                    rows.stream().filter(r -> r.getOdnosiSeNa() == OdnosiSeNa.CLAN_DOMACINSTVA).count());
            assertThrows(IllegalArgumentException.class, () -> service.applyDocumentTemplate(1, id, template));
        }
        assertEquals(17, service.listDocumentTypes().size());
        assertEquals(48, service.listRequirements(1).size());
    }

    @Test
    void preservesGeneralRulesAndRejectsWrongCompetition() throws SQLException {
        long id = service.addCategory(1, new KonkursInputs.Category("Fakultet", "", "2", "", true));
        int type = new ReferenceDao().insertDocumentType(database, "LICNA_KARTA", "Lična karta");
        service.addRequirement(1, new KonkursInputs.Requirement(null, type, false, "", "", null, "",
                OdnosiSeNa.STUDENT, "Ručni unos", true));
        assertThrows(IllegalArgumentException.class, () -> service.applyDocumentTemplate(1, id + 1, PredlozakKategorije.A));
        assertThrows(IllegalArgumentException.class, () -> service.applyDocumentTemplate(2, id, PredlozakKategorije.A));
        service.applyDocumentTemplate(1, id, PredlozakKategorije.A);
        var rows = service.listRequirements(1);
        assertEquals(7, rows.size());
        assertNull(rows.getFirst().getKategorijaId());
        assertFalse(rows.getFirst().isObavezan());
        assertEquals("Ručni unos", rows.getFirst().getNapomena());
    }

    @Test
    void storesSevenCategoriesInTheSelectedDraft() throws SQLException {
        var inputs = Arrays.stream(PredlozakKategorije.values())
                .map(t -> new KonkursInputs.Category(t.naziv(), t.opis(), "1", null, true)).toList();
        var ids = service.addCategories(1, inputs);
        var saved = service.listCategories(1);
        assertEquals(List.of("BB1", "BB2", "BB3", "BB4", "A", "B", "C"),
                saved.stream().map(c -> c.getNaziv().split(" – ")[0]).toList());
        assertEquals(ids, saved.stream().map(Kategorija::getId).toList());
        assertEquals(4, saved.stream().filter(c -> c.getOpis().startsWith("Bez bodovanja")).count());
        assertEquals(3, saved.stream().filter(c -> c.getOpis().startsWith("Uz bodovanje")).count());
        assertEquals(7, KonkursService.activeQuota(saved));
        assertEquals(7, auditCount());
        assertTrue(service.listCategories(2).isEmpty());
    }

    @Test
    void rollsBackBothCategoriesAndAuditOnDuplicate() throws SQLException {
        var input = new KonkursInputs.Category("Fakultet", "", "1", "", true);
        assertThrows(SQLException.class, () -> service.addCategories(1, List.of(input, input)));
        assertTrue(service.listCategories(1).isEmpty());
        assertEquals(0, auditCount());
    }

    @Test
    void checksTotalForBatchReactivationAndCompetitionEdits() throws SQLException {
        service.addCategory(1, new KonkursInputs.Category("Srednja škola", "", "4", "", true));
        long id = service.addCategory(1, new KonkursInputs.Category("Fakultet", "", "5", "", false));
        assertThrows(IllegalArgumentException.class, () -> service.addCategories(1, List.of(
                new KonkursInputs.Category("A", "", "2", "", true),
                new KonkursInputs.Category("B", "", "2", "", true))));
        assertThrows(IllegalArgumentException.class, () -> service.updateCategory(id,
                new KonkursInputs.Category("Fakultet", "", "5", "", true)));
        service.updateCategory(id, new KonkursInputs.Category("Fakultet", "", "3", "8,5", true));
        var changes = new KonkursInputs.Competition("Test", "2026/2027", "", "1200", "6",
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1), null, null);
        assertThrows(IllegalArgumentException.class, () -> service.updateCompetition(1, changes));
        assertEquals(7, KonkursService.activeQuota(service.listCategories(1)));
        assertEquals(2, service.listCategories(1).size());
    }

    @Test
    void requiresAdminDraftAndAtLeastOneCategory() {
        var input = new KonkursInputs.Category("Fakultet", "", "1", "", true);
        assertThrows(IllegalArgumentException.class, () -> service.addCategories(1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> service.addCategories(2, List.of(input)));
        Session.clear();
        assertThrows(SecurityException.class, () -> service.addCategories(1, List.of(input)));
    }

    private int auditCount() throws SQLException {
        try (var sql = database.createStatement(); var rows = sql.executeQuery("SELECT COUNT(*) FROM audit_log")) {
            rows.next();
            return rows.getInt(1);
        }
    }
}
