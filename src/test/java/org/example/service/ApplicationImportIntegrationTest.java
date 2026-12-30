package org.example.service;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.example.dao.ApplicationDao;
import org.example.dao.CategoryDao;
import org.example.dao.CompetitionDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.model.Student;
import org.example.service.ApplicationImportService.Result;
import org.example.service.ApplicationImportService.Target;
import org.example.util.ConnectionProvider;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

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

    @Nested
    class ChangesAfterPreview {
        private SessionUser admin;
        private Target target;
        private Long candidateId;

        @BeforeEach
        void openCompetition() throws SQLException {
            Session.setCurrentUser(users.findByUsername("demo.admin").orElseThrow());
            admin = Session.getCurrentUser();
            try (var c = connections.getConnection()) {
                var now = DateTimes.nowUtc();
                long competition = new CompetitionDao().insert(c, new Konkurs("VES-160", "2026/2027", null,
                        BigDecimal.TEN, 3, now.minusDays(1), now.plusDays(1), null, null,
                        StatusKonkursa.OTVOREN, admin.id()));
                long category = new CategoryDao().insert(c, new Kategorija(competition, "Uvoz", null, 3L, null, true));
                target = new Target(competition, category, "VES-160", "Uvoz");
            }
        }

        @AfterEach
        void removeFixtures() throws SQLException {
            if (candidateId != null) {
                change("DELETE FROM studenti WHERE korisnik_id = ?", candidateId);
                change("DELETE FROM korisnici WHERE id = ?", candidateId);
            }
            if (target != null) {
                change("DELETE FROM kategorije_stipendija WHERE id = ?", target.categoryId());
                change("DELETE FROM konkursi WHERE id = ?", target.competitionId());
            }
        }

        @ParameterizedTest
        @ValueSource(strings = {"csv", "xlsx"})
        void closedCompetitionRejectsPreviouslyValidPreview(String extension) throws Exception {
            var preview = service.preview(admin, target, template(extension));
            change("UPDATE konkursi SET status = 'ZATVOREN' WHERE id = ?", target.competitionId());
            var before = counts();
            var error = assertThrows(IllegalArgumentException.class, () -> service.save(admin, preview));
            assertTrue(error.getMessage().contains("Konkurs nije otvoren"));
            assertFalse(service.targets(admin).contains(target));
            assertEquals(before, counts());
        }

        @ParameterizedTest
        @ValueSource(strings = {"csv", "xlsx"})
        void disabledCategoryRejectsPreviouslyValidPreview(String extension) throws Exception {
            var preview = service.preview(admin, target, template(extension));
            change("UPDATE kategorije_stipendija SET aktivna = FALSE WHERE id = ?", target.categoryId());
            var before = counts();
            var error = assertThrows(IllegalArgumentException.class, () -> service.save(admin, preview));
            assertTrue(error.getMessage().contains("kategorija nije dostupna"));
            assertFalse(service.targets(admin).contains(target));
            assertEquals(before, counts());
        }

        @ParameterizedTest
        @ValueSource(strings = {"csv", "xlsx"})
        void expiredPreviewCannotBeConfirmedEvenAfterSameAdminLogsBackIn(String extension) throws Exception {
            var preview = service.preview(admin, target, template(extension));
            var before = counts();
            Session.clear();
            assertThrows(SecurityException.class, () -> service.save(admin, preview));
            Session.setCurrentUser(users.findByUsername("demo.admin").orElseThrow());
            var current = Session.getCurrentUser();
            assertEquals(admin.id(), current.id());
            assertThrows(SecurityException.class, () -> service.save(current, preview));
            assertEquals(before, counts());
        }

        @ParameterizedTest
        @CsvSource({
                "csv,  UPDATE korisnici SET ime = 'Ana' WHERE id = ?",
                "xlsx, UPDATE korisnici SET prezime = 'Novo' WHERE id = ?",
                "csv,  UPDATE korisnici SET email = 'novo160@example.invalid' WHERE id = ?",
                "xlsx, UPDATE korisnici SET korisnicko_ime = 'novo160' WHERE id = ?",
                "csv,  UPDATE studenti SET datum_rodjenja = '2002-12-03' WHERE korisnik_id = ?",
                "xlsx, UPDATE korisnici SET aktivan = FALSE WHERE id = ?"
        })
        void changedIdentityOnLastRowRollsBackBothEarlierCandidates(String extension, String update) throws Exception {
            var file = candidateFile(extension);
            var last = ApplicationImportFile.read(file).getLast();
            register(last);
            var preview = service.preview(admin, target, file);
            assertEquals(List.of(true, true, false), preview.rows().stream()
                    .map(ApplicationImportService.Row::newAccount).toList());
            change(update, candidateId);
            assertLastRowRejected(preview, "Podaci se ne podudaraju");
        }

        @ParameterizedTest
        @ValueSource(strings = {"csv", "xlsx"})
        void matchingProfileCreatedAfterPreviewStillRequiresNewPreview(String extension) throws Exception {
            var file = candidateFile(extension);
            var preview = service.preview(admin, target, file);
            assertTrue(preview.rows().stream().allMatch(ApplicationImportService.Row::newAccount));
            register(ApplicationImportFile.read(file).getLast());
            assertLastRowRejected(preview, "Profil se promijenio");
            var refreshed = service.preview(admin, target, file);
            assertFalse(refreshed.rows().getLast().newAccount());
        }

        private void assertLastRowRejected(ApplicationImportService.Preview preview, String reason) throws SQLException {
            var before = counts();
            var error = assertThrows(IllegalArgumentException.class, () -> service.save(admin, preview));
            assertTrue(error.getMessage().startsWith("Red 4"), error::getMessage);
            assertTrue(error.getMessage().contains(reason), error::getMessage);
            assertEquals(before, counts());
            assertTrue(users.findByUsername("test.ena160").isEmpty());
            assertTrue(users.findByUsername("test.adnan160").isEmpty());
            try (var c = connections.getConnection()) {
                assertTrue(new ApplicationDao().findByCompetitionId(c, target.competitionId()).isEmpty());
                assertTrue(new StudentDao().findByUserId(c, candidateId).isPresent());
            }
        }

        private void register(ApplicationImportFile.Entry entry) throws SQLException {
            try (var c = connections.getConnection()) {
                candidateId = users.insert(c, entry.firstName(), entry.lastName(), entry.username(),
                        entry.email(), "x".repeat(60), Role.STUDENT);
                var contact = entry.contact();
                var student = new Student(candidateId, entry.birth(), contact.address(), contact.town(), contact.municipality());
                student.setJmbg(entry.jmbg());
                new StudentDao().insert(c, candidateId, student);
            }
        }

        // Odvojeni testni identiteti da uspješni uvoz predloška ne utiče na ove provjere.
        private Path candidateFile(String extension) throws Exception {
            String csv = Files.readString(template("csv")).replace("47@", "160@").replace("47;", "160;")
                    .replace("0403004001017", "0403004001602")
                    .replace("1707003001024", "1707003001601")
                    .replace("0212002001036", "0212002001605");
            var file = folder.resolve("kandidati." + extension);
            if (extension.equals("csv")) return Files.writeString(file, csv);
            try (var book = new XSSFWorkbook(); var out = Files.newOutputStream(file)) {
                var sheet = book.createSheet();
                int index = 0;
                for (var line : csv.lines().toList()) {
                    var row = sheet.createRow(index++);
                    String[] fields = line.replace("\uFEFF", "").split(";");
                    for (int i = 0; i < fields.length; i++) row.createCell(i).setCellValue(fields[i]);
                }
                book.write(out);
            }
            return file;
        }

        private void change(String sql, long id) throws SQLException {
            try (var c = connections.getConnection(); var statement = c.prepareStatement(sql)) {
                statement.setLong(1, id);
                assertEquals(1, statement.executeUpdate());
            }
        }

        private record Counts(long users, long settings, long students, long drafts, long members, long audit) {}

        private Counts counts() throws SQLException {
            try (var c = connections.getConnection(); var statement = c.createStatement();
                 var rows = statement.executeQuery("""
                         SELECT (SELECT COUNT(*) FROM korisnici), (SELECT COUNT(*) FROM korisnicke_postavke),
                                (SELECT COUNT(*) FROM studenti), (SELECT COUNT(*) FROM prijave),
                                (SELECT COUNT(*) FROM clanovi_domacinstva), (SELECT COUNT(*) FROM audit_log)
                         """)) {
                assertTrue(rows.next());
                return new Counts(rows.getLong(1), rows.getLong(2), rows.getLong(3),
                        rows.getLong(4), rows.getLong(5), rows.getLong(6));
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
