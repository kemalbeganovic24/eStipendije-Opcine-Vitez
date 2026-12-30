package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.dao.CategoryDao;
import org.example.dao.CompetitionDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.service.ApplicationImportService.Result;
import org.example.util.ConnectionProvider;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;

/** Isključivo lokalna testna baza sa svježe učitanim demo podacima. */
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "VES43_TEST_PORT", matches = "[0-9]+")
class ApplicationImportIntegrationTest {
    @TempDir Path folder;
    private final ConnectionProvider connections = () -> DriverManager.getConnection(
            "jdbc:mysql://127.0.0.1:" + System.getenv("VES43_TEST_PORT")
                    + "/estipendija_ves43_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
            "ves43_tester", System.getenv("VES43_TEST_PASSWORD"));
    private final UserDao users = new UserDao(connections);
    private final ApplicationImportService service = new ApplicationImportService(connections);

    @AfterEach
    void logout() {
        Session.clear();
    }

    @Test
    void importsExcelAsEditableDraftsAndRollsBackStaleCsvWithoutChangingProfiles() throws Exception {
        Session.setCurrentUser(users.findByUsername("demo.admin").orElseThrow());
        var admin = Session.getCurrentUser();
        var targets = service.targets(admin);
        var target = targets.getFirst();
        var excel = template("xlsx");
        var csv = template("csv");
        var preview = service.preview(admin, target, excel);
        assertEquals(3, preview.rows().size());
        assertTrue(preview.rows().stream().allMatch(ApplicationImportService.Row::newAccount));
        assertTrue(users.findByUsername("test.ena47").isEmpty());

        // Naknadna zamjena datoteke ne smije promijeniti pregledane podatke.
        Files.writeString(excel, "promjena");
        assertEquals(new Result(3, 3), service.save(admin, preview));
        var duplicate = assertThrows(IllegalArgumentException.class, () -> service.preview(admin, targets.getLast(), csv));
        assertTrue(duplicate.getMessage().contains("JMBG"));
        assertFalse(duplicate.getMessage().contains("0403004"));

        var ena = users.findByUsername("test.ena47").orElseThrow();
        long competitionId;
        try (var c = connections.getConnection()) {
            var now = DateTimes.nowUtc();
            competitionId = new CompetitionDao().insert(c, new Konkurs("VES-47", "2026/2027", null,
                    BigDecimal.TEN, 3, now.minusDays(1), now.plusDays(1), null, null,
                    StatusKonkursa.OTVOREN, admin.id()));
            new CategoryDao().insert(c, new Kategorija(competitionId, "Test uvoza", null, 3L, null, true));
        }
        try {
            var other = service.targets(admin).stream().filter(t -> t.competitionId() == competitionId).findFirst().orElseThrow();
            var lines = Files.readAllLines(csv);
            var first = Files.writeString(folder.resolve("prvi.csv"), lines.getFirst() + "\n"
                    + lines.get(1).replace("Probna ulica 1", "Tuđa adresa"));
            var mismatch = Files.writeString(folder.resolve("pogresan.csv"), Files.readString(first).replace("Ena", "Ana"));
            assertThrows(IllegalArgumentException.class, () -> service.preview(admin, other, mismatch));

            var all = service.preview(admin, other, csv);
            assertTrue(all.rows().stream().noneMatch(ApplicationImportService.Row::newAccount));
            var second = Files.writeString(folder.resolve("drugi.csv"), lines.getFirst() + "\n" + lines.get(2));
            assertEquals(new Result(1, 0), service.save(admin, service.preview(admin, other, second)));

            // Drugi red podataka je u međuvremenu uvezen. Prvi se mora poništiti.
            var conflict = assertThrows(IllegalArgumentException.class, () -> service.save(admin, all));
            assertTrue(conflict.getMessage().contains("Red 3"));
            try (var c = connections.getConnection()) {
                assertEquals(1, new ApplicationDao().findByCompetitionId(c, competitionId).size());
            }
            assertEquals(new Result(1, 0), service.save(admin, service.preview(admin, other, first)));
            try (var c = connections.getConnection()) {
                var student = new StudentDao().findByUserId(c, ena.user().getId()).orElseThrow();
                assertEquals("Probna ulica 1", student.getAdresa());
                assertEquals(2, new ApplicationDao().findByStudentId(c, student.getId()).size());
                try (var sql = c.prepareStatement("""
                        SELECT COUNT(*) FROM audit_log WHERE korisnik_id = ? AND entitet = 'prijave'
                            AND opis LIKE 'Uvezen nacrt%' AND opis NOT LIKE '%0403004%'
                        """)) {
                    sql.setLong(1, admin.id());
                    try (var rows = sql.executeQuery()) {
                        assertTrue(rows.next());
                        assertEquals(5, rows.getInt(1));
                    }
                }
            }
            Session.setCurrentUser(ena);
            assertThrows(SecurityException.class, () -> service.save(admin, all));
            var studentService = new ApplicationService(connections, folder);
            var draft = studentService.open(Session.getCurrentUser(), target.competitionId());
            assertEquals(StatusPrijave.DRAFT, draft.application().getStatus());
            assertEquals(target.categoryId(), draft.application().getKategorijaId());
            assertEquals(new BigDecimal("9.45"), draft.application().getProsjekOcjenaSnapshot());
            assertNull(draft.application().getBrojProtokola());
            assertEquals(1, draft.members().size());
            assertTrue(draft.members().getFirst().applicant());
            assertTrue(assertThrows(IllegalArgumentException.class, () ->
                    studentService.submit(Session.getCurrentUser(), target.competitionId())).getMessage().contains("prilozi"));
        } finally {
            try (var c = connections.getConnection();
                 var close = c.prepareStatement("UPDATE konkursi SET status='ZATVOREN' WHERE id=?")) {
                close.setLong(1, competitionId);
                close.executeUpdate();
            }
        }
    }

    private Path template(String extension) throws Exception {
        String name = "prijave." + extension;
        try (var input = getClass().getResourceAsStream("/templates/" + name)) {
            var file = folder.resolve(name);
            Files.copy(input, file);
            return file;
        }
    }
}
