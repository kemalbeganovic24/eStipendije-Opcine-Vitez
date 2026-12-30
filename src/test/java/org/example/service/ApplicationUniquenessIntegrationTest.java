package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.dao.ApplicationDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.Application;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument.Slot;
import org.example.model.Role;
import org.example.model.StatusPrijave;
import org.example.service.ApplicationDraft.Changes;
import org.example.service.ApplicationDraft.Contact;
import org.example.service.ApplicationDraft.Studies;
import org.example.util.ConnectionProvider;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** VES-46: samo zasebna lokalna MySQL baza sa svježim demo podacima. */
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "VES43_TEST_PORT", matches = "[0-9]+")
class ApplicationUniquenessIntegrationTest {
    @TempDir Path directory;
    private final ConnectionProvider connections = () -> DriverManager.getConnection(
            "jdbc:mysql://127.0.0.1:" + System.getenv("VES43_TEST_PORT")
                    + "/estipendija_ves43_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
            "ves43_tester", System.getenv("VES43_TEST_PASSWORD"));
    private final UserDao users = new UserDao(connections);
    private final ApplicationDao applications = new ApplicationDao();
    private final Studies studies = new Studies("Demo", "Fakultet", "Studij", CiklusStudija.I, 2, new BigDecimal("9.50"));

    @AfterEach
    void logout() {
        Session.clear();
    }

    @Test
    void concurrentCreationAndSubmissionLeaveOneApplicationAndOneProtocol() throws Exception {
        Session.setCurrentUser(users.findByUsername("demo.nejla").orElseThrow());
        var actor = Session.getCurrentUser();
        var service = new ApplicationService(connections, directory.resolve("stored"));
        long competition = service.available(actor).getFirst().getId();
        var initial = service.open(actor, competition);
        long student = initial.student().getId();
        assertNull(initial.application().getId());
        try (var c = connections.getConnection()) {
            // Isti JMBG već ima prijavu na drugom konkursu iz demo podataka.
            assertTrue(applications.findByStudentId(c, student).stream().anyMatch(a -> a.getKonkursId() != competition));
        }

        long first = initial.categories().getFirst().getId();
        long second = initial.categories().getLast().getId();
        assertNotEquals(first, second);
        var create = changes(initial, first, Map.of());
        var saved = runTwiceExpectOneSuccess(() -> service.save(actor, create), "JMBG već postoji nacrt");

        var draft = service.open(actor, competition);
        assertEquals(saved.application().getId(), draft.application().getId());
        var edited = service.save(actor, changes(draft, second, requiredFiles(draft, second)));
        assertEquals(draft.application().getId(), edited.application().getId());
        var submitted = runTwiceExpectOneSuccess(() -> service.submit(actor, competition),
                "JMBG već postoji prijava na ovaj konkurs");
        assertEquals(edited.application().getId(), submitted.getId());
        assertEquals(StatusPrijave.PODNESENA, submitted.getStatus());
        assertEquals(second, submitted.getKategorijaId());
        assertNotNull(submitted.getBrojProtokola());
        assertTrue(service.available(actor).stream().noneMatch(k -> k.getId() == competition));
        assertThrows(IllegalArgumentException.class, () -> service.open(actor, competition));
        assertThrows(IllegalArgumentException.class, () -> service.save(actor, create));
        var duplicate = assertThrows(IllegalArgumentException.class, () -> service.submit(actor, competition));
        assertTrue(duplicate.getMessage().contains("JMBG već postoji prijava na ovaj konkurs"));
        assertFalse(duplicate.getMessage().contains(initial.student().getJmbg()));

        try (var c = connections.getConnection()) {
            var otherCategory = new Application(student, competition, first);
            var sql = assertThrows(SQLException.class, () -> applications.insert(c, otherCategory));
            assertEquals(1062, sql.getErrorCode());
            assertThrows(IllegalArgumentException.class, () -> KonkursSqlErrors.applicationInsert(sql));
            var rows = applications.findByCompetitionId(c, competition).stream()
                    .filter(a -> a.getStudentId() == student).toList();
            assertEquals(1, rows.size());
            assertEquals(submitted.getBrojProtokola(), rows.getFirst().getBrojProtokola());
        }

        Session.setCurrentUser(users.findByUsername("demo.mirza").orElseThrow());
        var other = Session.getCurrentUser();
        var another = service.open(other, competition);
        assertNotEquals(initial.student().getJmbg(), another.student().getJmbg());
        assertNotNull(service.save(other, changes(another, first, Map.of())).application().getId());
    }

    private <T> T runTwiceExpectOneSuccess(Callable<T> request, String expectedMessage) throws Exception {
        var start = new CyclicBarrier(2);
        Callable<T> attempt = () -> {
            start.await(10, TimeUnit.SECONDS);
            try {
                return request.call();
            } catch (IllegalArgumentException error) {
                assertTrue(error.getMessage().contains(expectedMessage), error::getMessage);
                return null;
            }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(attempt);
            var b = executor.submit(attempt);
            T first = a.get(30, TimeUnit.SECONDS);
            T second = b.get(30, TimeUnit.SECONDS);
            assertNotEquals(first == null, second == null, "Tačno jedan zahtjev mora uspjeti.");
            return first != null ? first : second;
        }
    }

    @Test
    void databaseRejectsTheSameJmbgOnAnotherAccount() throws Exception {
        var students = new StudentDao();
        var existing = users.findByUsername("demo.tarik").orElseThrow();
        try (var c = connections.getConnection()) {
            c.setAutoCommit(false);
            try {
                var profile = students.findByUserId(c, existing.user().getId()).orElseThrow();
                long user = users.insert(c, "Test", "Kandidat", "ves46.test", "ves46@example.invalid",
                        "x".repeat(60), Role.STUDENT);
                var sql = assertThrows(SQLException.class, () -> students.insert(c, user, profile));
                assertEquals(1062, sql.getErrorCode());
                assertTrue(sql.getMessage().contains("uq_studenti_jmbg"));
            } finally {
                c.rollback();
            }
        }
    }

    private Map<Slot, Path> requiredFiles(ApplicationDraft draft, long category) throws Exception {
        var pdf = directory.resolve("dokaz.pdf");
        try (var document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(pdf.toFile());
        }
        Map<Slot, Path> uploads = new HashMap<>();
        DraftRules.missingDocuments(draft.applicable(category, studies, draft.members()), Map.of())
                .forEach(slot -> uploads.put(slot, pdf));
        return uploads;
    }

    private Changes changes(ApplicationDraft draft, long category, Map<Slot, Path> uploads) {
        var app = draft.application();
        return new Changes(app.getKonkursId(), category, app.getId(), app.getAzuriranAt(),
                draft.student().getAzuriranAt(), Contact.from(draft.student()), studies, draft.members(), uploads, Set.of());
    }
}
