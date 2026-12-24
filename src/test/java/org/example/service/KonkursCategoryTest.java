package org.example.service;

import org.example.dao.*;
import org.example.model.AuthUser;
import org.example.model.Kategorija;
import org.example.model.PredlozakKategorije;
import org.example.model.Role;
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
