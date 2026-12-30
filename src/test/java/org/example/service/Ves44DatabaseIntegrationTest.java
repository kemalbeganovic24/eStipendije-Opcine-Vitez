package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.dao.ApplicationDao;
import org.example.dao.CategoryDao;
import org.example.dao.CompetitionDao;
import org.example.dao.DocumentDao;
import org.example.dao.ReferenceDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Integrity;
import org.example.model.DraftDocument.Slot;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusKonkursa;
import org.example.model.Student;
import org.example.service.ApplicationDraft.Changes;
import org.example.service.ApplicationDraft.Contact;
import org.example.service.ApplicationDraft.Studies;
import org.example.util.DatabaseConnection;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Samo izmišljeni podaci u jednoj transakciji. Test nikad ne potvrđuje upis u bazu. */
@Tag("integration")
@EnabledIfSystemProperty(named = "ves44.test.database", matches = "local|aiven")
class Ves44DatabaseIntegrationTest {
    @TempDir Path directory;
    private final UserDao users = new UserDao();
    private final DocumentDao documents = new DocumentDao();

    @Test
    void savesRelativePathsAndHashesAndKeepsSeparateVersions() throws Exception {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            long applicationId;
            long pdfId;
            long userId;
            try {
                var actor = createStudent(c);
                userId = actor.id();
                long competition = createCompetition(c);
                Path storage = directory.resolve("storage");
                var service = new ApplicationService(() -> statementsOnly(c), storage);
                var draft = service.open(actor, competition);
                long requirement = draft.requirements().getFirst().getId();
                var first = new Slot(requirement, null);
                var second = new Slot(requirement, null, 2);
                var member = new Slot(draft.requirements().getLast().getId(), 0L);
                var source = pdf("Potvrda Č.PDF", 1);
                var other = pdf("Drugi.pdf", 2);
                var saved = service.save(actor, changes(draft, Map.of(first, source, second, other, member, source), Set.of()));
                applicationId = saved.application().getId();
                var memberSlot = new Slot(member.requirementId(), saved.members().getFirst().key());
                assertEquals(Set.of(first, second, memberSlot), saved.documents().keySet());
                assertTrue(saved.documents().values().stream().allMatch(d -> d.integrity() == Integrity.VERIFIED));
                var rows = documents.findByApplicationId(c, applicationId);
                assertEquals(3, rows.size());
                var row = rows.stream().filter(d -> d.getZahtjevDokumentaId() == requirement && d.getRedniBroj() == 1)
                        .findFirst().orElseThrow();
                pdfId = row.getPdfDatotekaId();
                var metadata = documents.findPdfById(c, pdfId).orElseThrow();
                assertEquals(actor.id(), metadata.uploadedBy());
                assertEquals(source.getFileName().toString(), metadata.originalName());
                assertEquals("prijava-" + applicationId + "/" + metadata.safeName(), metadata.storageKey());
                assertEquals(Files.size(source), metadata.sizeBytes());
                assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source))),
                        metadata.sha256());
                Path copy = storage.resolve(metadata.storageKey());
                assertEquals(-1, Files.mismatch(source, copy));

                // Zahtjev iz baze ima limit od 1 MB. Neuspjela zamjena ne smije promijeniti verziju.
                Path oversized = Files.write(directory.resolve("veliki.pdf"), new byte[1048577]);
                Path fake = Files.writeString(directory.resolve("slika.pdf"), "PNG slika");
                for (Path invalid : List.of(oversized, fake)) {
                    var input = changes(saved, Map.of(first, invalid), Set.of());
                    var error = assertThrows(IllegalArgumentException.class, () -> service.save(actor, input));
                    assertTrue(error.getMessage().contains(invalid == oversized ? "1 MB" : "PDF"));
                }
                assertEquals(saved.documents(), service.open(actor, competition).documents());
                assertEquals(3, documents.findByApplicationId(c, applicationId).size());
                try (var copies = Files.walk(storage)) {
                    assertEquals(3, copies.filter(Files::isRegularFile).count());
                }

                byte[] changed = Files.readAllBytes(copy);
                changed[0] ^= 1;
                Files.write(copy, changed);
                var resumed = service.open(actor, competition);
                assertEquals(Integrity.MISMATCH, resumed.documents().get(first).integrity());
                assertEquals(Integrity.VERIFIED, resumed.documents().get(second).integrity());
                var replaced = service.save(actor, changes(resumed, Map.of(first, other), Set.of()));
                assertEquals(2, replaced.documents().get(first).version());
                assertEquals(List.of(new DraftDocument.PreviousVersion(1, metadata.originalName(), metadata.sizeBytes(),
                        row.getKreiranAt())), replaced.documents().get(first).history());
                assertEquals(Integrity.VERIFIED, replaced.documents().get(first).integrity());
                assertEquals(saved.documents().get(second), replaced.documents().get(second));
                assertEquals(4, documents.findByApplicationId(c, applicationId).size());
                assertTrue(Files.exists(copy));

                var third = pdf("Treći.pdf", 3);
                service.save(actor, changes(replaced, Map.of(first, third), Set.of()));
                var reopened = service.open(actor, competition);
                var latest = reopened.documents().get(first);
                assertEquals(3, latest.version());
                assertEquals("Treći.pdf", latest.name());
                assertEquals(List.of(2, 1), latest.history().stream().map(DraftDocument.PreviousVersion::version).toList());
                assertEquals(List.of("Drugi.pdf", "Potvrda Č.PDF"),
                        latest.history().stream().map(DraftDocument.PreviousVersion::name).toList());
                assertEquals(saved.documents().get(second), reopened.documents().get(second));
                assertEquals(saved.documents().get(memberSlot), reopened.documents().get(memberSlot));
                var versions = documents.findByApplicationId(c, applicationId).stream()
                        .filter(d -> d.getZahtjevDokumentaId() == requirement && d.getRedniBroj() == 1).toList();
                assertEquals(3, versions.size());
                assertEquals(row.getId(), versions.getFirst().getId());
                assertEquals(pdfId, versions.getFirst().getPdfDatotekaId());
                assertEquals(3, versions.stream().map(d -> d.getPdfDatotekaId()).distinct().count());
                assertEquals(metadata, documents.findPdfById(c, pdfId).orElseThrow());
                assertArrayEquals(changed, Files.readAllBytes(copy));
                assertEquals(-1, Files.mismatch(other, storage.resolve(replaced.documents().get(first).storageKey())));

                var removed = service.save(actor, changes(reopened, Map.of(), Set.of(first)));
                assertEquals(Set.of(second, memberSlot), removed.documents().keySet());
                assertEquals(2, documents.findByApplicationId(c, applicationId).size());
                assertTrue(documents.findPdfById(c, pdfId).isEmpty());
                assertFalse(Files.exists(copy));
                assertFalse(Files.exists(storage.resolve(replaced.documents().get(first).storageKey())));
                assertTrue(Files.exists(storage.resolve(removed.documents().get(second).storageKey())));
                assertTrue(Files.exists(source));
                assertFalse(c.getAutoCommit());
                pdfId = documents.findByApplicationId(c, applicationId).getFirst().getPdfDatotekaId();
            } finally {
                Session.clear();
                c.rollback();
            }
            assertTrue(users.findById(c, userId).isEmpty());
            assertTrue(new ApplicationDao().findById(c, applicationId).isEmpty());
            assertTrue(documents.findPdfById(c, pdfId).isEmpty());
        }
    }

    private Connection connect() throws SQLException {
        if ("aiven".equals(System.getProperty("ves44.test.database"))) {
            return DatabaseConnection.getConnection();
        }
        int port = Integer.parseInt(System.getenv("VES43_TEST_PORT"));
        return DriverManager.getConnection("jdbc:mysql://127.0.0.1:" + port
                + "/estipendija_ves43_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
                "ves43_tester", System.getenv("VES43_TEST_PASSWORD"));
    }

    // Servis izvršava stvarni SQL. Samo test upravlja transakcijom i zatvara konekciju.
    private Connection statementsOnly(Connection transaction) throws SQLException {
        Connection handle = mock(Connection.class);
        Savepoint start = transaction.setSavepoint();
        doAnswer(call -> {
            transaction.rollback(start);
            return null;
        }).when(handle).rollback();
        when(handle.prepareStatement(anyString())).thenAnswer(call ->
                transaction.prepareStatement(call.getArgument(0)));
        when(handle.prepareStatement(anyString(), anyInt())).thenAnswer(call ->
                transaction.prepareStatement(call.getArgument(0), call.<Integer>getArgument(1)));
        return handle;
    }

    private SessionUser createStudent(Connection c) throws SQLException {
        long user = createUser(c, Role.STUDENT);
        Student student = new Student(user, LocalDate.of(2000, 1, 1), "Test 44", "Vitez", "Vitez");
        student.setImeRoditelja("Haris");
        student.setTelefon("060-000-0044");
        student.setJmbg("000" + ThreadLocalRandom.current().nextLong(1_000_000_000L, 10_000_000_000L));
        new StudentDao().insert(c, user, student);
        Session.setCurrentUser(users.findById(c, user).orElseThrow());
        return Session.getCurrentUser();
    }

    private long createUser(Connection c, Role role) throws SQLException {
        String name = "ves44." + UUID.randomUUID();
        return users.insert(c, "Test", "Primjer", name, name + "@example.invalid", "x".repeat(60), role);
    }

    private long createCompetition(Connection c) throws SQLException {
        var now = DateTimes.nowUtc();
        long competition = new CompetitionDao().insert(c, new Konkurs("Test VES-44", "2026/2027", null,
                BigDecimal.TEN, 1, now.minusDays(1), now.plusDays(1), null, null, StatusKonkursa.OTVOREN,
                createUser(c, Role.ADMIN)));
        new CategoryDao().insert(c, new Kategorija(competition, "Test", null, 1L, null, true));
        var types = new ReferenceDao().findDocumentTypes(c);
        documents.insertRequirement(c, new RequiredDocument(competition, null, types.getFirst().id(), true,
                null, null, null, 1048576L, OdnosiSeNa.STUDENT, null, true));
        documents.insertRequirement(c, new RequiredDocument(competition, null, types.getLast().id(), false,
                null, null, null, null, OdnosiSeNa.CLAN_DOMACINSTVA, null, true));
        return competition;
    }

    private Changes changes(ApplicationDraft draft, Map<Slot, Path> uploads, Set<Slot> removals) {
        var app = draft.application();
        return new Changes(app.getKonkursId(), draft.categories().getFirst().getId(), app.getId(), app.getAzuriranAt(),
                draft.student().getAzuriranAt(), Contact.from(draft.student()),
                new Studies("Demo univerzitet", "Testni fakultet", "Informatika", CiklusStudija.I, 2,
                        new BigDecimal("9.00")), draft.members(), uploads, removals);
    }

    private Path pdf(String name, int pages) throws Exception {
        Path source = directory.resolve(name);
        try (var pdf = new PDDocument()) {
            for (int i = 0; i < pages; i++) {
                pdf.addPage(new PDPage());
            }
            pdf.save(source.toFile());
        }
        return source;
    }
}
