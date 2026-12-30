package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.dao.ApplicationDao;
import org.example.dao.UserDao;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument.Integrity;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;
import org.example.service.ApplicationDraft.Changes;
import org.example.service.ApplicationDraft.Contact;
import org.example.service.ApplicationDraft.Studies;
import org.example.util.Session;
import org.h2.jdbc.JdbcConnection;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationDraftTest {
    private static final long COMPETITION = 3;
    private static final long MERIT = 10;
    private static final long SPORT = 11;
    private static final Slot GRADES = new Slot(20, null);
    private static final Slot RESULTS = new Slot(21, null);
    private static final Studies STUDIES = new Studies("Univerzitet", "Fakultet", "Pravo",
            CiklusStudija.I, 2, new BigDecimal("9.10"));

    @TempDir Path directory;
    private Path storage;
    private Connection keeper;
    private SessionUser actor;
    private ApplicationService service;
    private ApplicationDraft initial;

    @BeforeEach
    void setup() throws Exception {
        String url = "jdbc:h2:mem:draft_" + UUID.randomUUID() + ";MODE=MySQL;TIME ZONE=UTC";
        keeper = DriverManager.getConnection(url, "sa", "");
        try (var sql = new InputStreamReader(getClass().getResourceAsStream("application-draft.sql"),
                StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        Session.setCurrentUser(new UserDao().findById(keeper, 1).orElseThrow());
        actor = Session.getCurrentUser();
        storage = Files.createDirectory(directory.resolve("stored"));
        service = new ApplicationService(() -> new JdbcConnection(url, new Properties(), "sa", "", false) {
            // H2 nema MySQL dijeljeno zaključavanje ni funkciju UTC_TIMESTAMP.
            @Override
            public PreparedStatement prepareStatement(String sql) throws SQLException {
                return super.prepareStatement(sql.replace("FOR SHARE", "FOR UPDATE")
                        .replace("UTC_TIMESTAMP(6)", "LOCALTIMESTAMP(6)"));
            }
        }, storage);
        initial = service.open(actor, COMPETITION);
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @Test
    void staleDraftCannotOverwriteNewerChangesOrRemoveItsAttachment() throws Exception {
        var saved = save(initial, MERIT, Map.of(GRADES, pdf("ocjene.pdf")), Set.of());
        var old = changes(saved, SPORT, Map.of(), Set.of(GRADES));
        // Izmjena iz druge konekcije, nezavisno od preciznosti sistemskog sata u CI-u.
        execute("UPDATE prijave SET fakultet_snapshot = 'Novi fakultet', azuriran_at = DATEADD(SECOND, 1, azuriran_at)");
        var newer = service.open(actor, COMPETITION);
        assertNotEquals(old.draftVersion(), newer.application().getAzuriranAt());
        assertEquals(old.profileVersion(), newer.student().getAzuriranAt());
        long audits = count("audit_log");

        var error = assertThrows(IllegalArgumentException.class, () -> service.save(actor, old));
        assertTrue(error.getMessage().contains("međuvremenu izmijenjeni"));
        assertUnchanged(newer, audits);
    }

    @Test
    void secondSaveOfNewFormCannotCreateAnotherDraft() throws SQLException {
        var saved = save(initial, MERIT, Map.of(), Set.of());
        long audits = count("audit_log");
        var error = assertThrows(IllegalArgumentException.class, () -> save(initial, SPORT, Map.of(), Set.of()));
        assertTrue(error.getMessage().contains("već postoji nacrt"));
        assertUnchanged(saved, audits);
    }

    @Test
    void changedProfileCannotBeOverwrittenByOpenForm() throws SQLException {
        var saved = save(initial, MERIT, Map.of(), Set.of());
        long audits = count("audit_log");
        execute("UPDATE studenti SET adresa = 'Nova adresa', azuriran_at = DATEADD(SECOND, 1, azuriran_at)");
        var error = assertThrows(IllegalArgumentException.class, () -> save(saved, SPORT, Map.of(), Set.of()));
        assertTrue(error.getMessage().contains("međuvremenu izmijenjeni"));
        var current = service.open(actor, COMPETITION);
        assertEquals("Nova adresa", current.student().getAdresa());
        assertEquals(MERIT, current.application().getKategorijaId());
        assertEquals(saved.application().getAzuriranAt(), current.application().getAzuriranAt());
        assertEquals(audits, count("audit_log"));
    }

    @ParameterizedTest
    @ValueSource(longs = {12, 13})
    void cannotSwitchToInactiveOrAnotherCompetitionsCategory(long category) throws SQLException {
        var saved = save(initial, MERIT, Map.of(), Set.of());
        long audits = count("audit_log");
        var error = assertThrows(IllegalArgumentException.class, () -> save(saved, category, Map.of(), Set.of()));
        assertTrue(error.getMessage().contains("aktivnu kategoriju"));
        assertUnchanged(saved, audits);
    }

    @Test
    void categoryChangeRequiresExplicitRemovalAndUsesNewRequirements() throws Exception {
        var original = pdf("ocjene.pdf");
        var saved = save(initial, MERIT, Map.of(GRADES, original), Set.of());
        long audits = count("audit_log");
        var error = assertThrows(IllegalArgumentException.class, () -> save(saved, SPORT, Map.of(), Set.of()));
        assertTrue(error.getMessage().contains("Provjerite priloge"));
        assertUnchanged(saved, audits);

        var changed = save(saved, SPORT, Map.of(), Set.of(GRADES));
        assertEquals(saved.application().getId(), changed.application().getId());
        assertEquals(SPORT, changed.application().getKategorijaId());
        assertEquals(Set.of(RESULTS), changed.applicable(SPORT, STUDIES, changed.members()).keySet());
        assertTrue(changed.documents().isEmpty());
        assertTrue(storedFiles().isEmpty());
        assertTrue(Files.exists(original));
        assertEquals(0, count("dokumenti_prijave"));
        assertEquals(0, count("pdf_datoteke"));
        assertSubmissionRejected(changed, "Nedostaju obavezni prilozi");
    }

    @Test
    void removalDeletesAllVersionsOfOneAttachmentAndPreservesTheOther() throws Exception {
        var second = new Slot(GRADES.requirementId(), null, 2);
        var first = save(initial, MERIT, Map.of(GRADES, pdf("prvi.pdf"), second, pdf("drugi.pdf")), Set.of());
        var revised = save(first, MERIT, Map.of(GRADES, pdf("izmjena.pdf")), Set.of());
        assertEquals(2, revised.documents().get(GRADES).version());
        assertEquals(3, storedFiles().size());

        var removed = save(revised, MERIT, Map.of(), Set.of(GRADES));
        var retained = revised.documents().get(second);
        assertEquals(Integrity.VERIFIED, retained.integrity());
        assertEquals(Map.of(second, retained), removed.documents());
        assertEquals(Set.of(storage.resolve(retained.storageKey())), storedFiles());
        assertEquals(1, count("dokumenti_prijave"));
        assertEquals(1, count("pdf_datoteke"));
    }

    @Test
    void removingAttachmentKeepsPdfReferencedByAnotherRecord() throws Exception {
        var saved = save(initial, MERIT, Map.of(GRADES, pdf("ocjene.pdf")), Set.of());
        var stored = storage.resolve(saved.documents().get(GRADES).storageKey());
        execute("INSERT INTO zalbe (prilog_pdf_id) SELECT id FROM pdf_datoteke");

        var removed = save(saved, MERIT, Map.of(), Set.of(GRADES));
        assertTrue(removed.documents().isEmpty());
        assertEquals(0, count("dokumenti_prijave"));
        assertEquals(1, count("pdf_datoteke"));
        assertEquals(Set.of(stored), storedFiles());
    }

    @Test
    void cannotRemoveUnknownAttachmentOrReplaceAndRemoveSameSlot() throws Exception {
        var file = pdf("ocjene.pdf");
        var saved = save(initial, MERIT, Map.of(GRADES, file), Set.of());
        long audits = count("audit_log");
        assertThrows(IllegalArgumentException.class, () -> save(saved, MERIT, Map.of(), Set.of(RESULTS)));
        assertThrows(IllegalArgumentException.class, () -> save(saved, MERIT, Map.of(GRADES, file), Set.of(GRADES)));
        assertUnchanged(saved, audits);
    }

    @Test
    void cannotSubmitUnsavedForm() throws SQLException {
        var error = assertThrows(IllegalArgumentException.class, () -> service.submit(actor, COMPETITION));
        assertTrue(error.getMessage().contains("Prvo sačuvajte nacrt"));
        assertEquals(0, count("prijave"));
        assertEquals(0, count("audit_log"));
    }

    @Test
    void submissionRechecksCategoryAndMinimumAverage() throws Exception {
        var saved = save(initial, MERIT, Map.of(GRADES, pdf("ocjene.pdf")), Set.of());
        execute("UPDATE kategorije_stipendija SET min_prosjek = 9.50 WHERE id = 10");
        assertSubmissionRejected(saved, "ispod minimuma");
        execute("UPDATE kategorije_stipendija SET aktivna = FALSE WHERE id = 10");
        assertSubmissionRejected(saved, "aktivnu kategoriju");
    }

    @Test
    void invalidPdfRollsBackFirstSaveAndRemovesPartialCopy() throws Exception {
        var invalid = Files.writeString(directory.resolve("neispravan.pdf"), "Ovo nije PDF");
        var error = assertThrows(IllegalArgumentException.class,
                () -> save(initial, MERIT, Map.of(GRADES, invalid), Set.of()));
        assertTrue(error.getMessage().contains("PDF"));
        assertEquals(0, count("prijave"));
        assertEquals(0, count("clanovi_domacinstva"));
        assertEquals(0, count("audit_log"));
        assertTrue(storedFiles().isEmpty());
        assertTrue(Files.exists(invalid));
    }

    @Test
    void failedDocumentInsertRestoresProfileDraftHouseholdAndPreviousPdf() throws Exception {
        var saved = save(initial, MERIT, Map.of(GRADES, pdf("ocjene.pdf")), Set.of());
        long audits = count("audit_log");
        var parent = new HouseholdMember(-1, "Aida Primjer", HouseholdMember.Relation.MAJKA,
                1976, HouseholdMember.MemberStatus.ZAPOSLEN, false, List.of());
        var edit = new Changes(COMPETITION, SPORT, saved.application().getId(), saved.application().getAzuriranAt(),
                saved.student().getAzuriranAt(), new Contact("Aida", "Ulica 2", "Vitez", "Vitez", "061 123 456"),
                STUDIES, List.of(saved.members().getFirst(), parent), Map.of(RESULTS, pdf("sport.pdf")), Set.of(GRADES));
        // Greška tek nakon uklanjanja prethodnog priloga i kopiranja novog PDF-a.
        execute("ALTER TABLE dokumenti_prijave ADD CONSTRAINT zabrani_sport CHECK (zahtjev_dokumenta_id <> 21)");
        var error = assertThrows(SQLException.class, () -> service.save(actor, edit));
        assertEquals("23513", error.getSQLState());
        assertUnchanged(saved, audits);
        assertEquals(1, count("pdf_datoteke"));
        assertEquals(1, count("dokumenti_prijave"));
        assertEquals(Set.of(storage.resolve(saved.documents().get(GRADES).storageKey())), storedFiles());
    }

    @Test
    void failedSubmissionAuditRestoresDraftAndAllowsRetry() throws Exception {
        var saved = save(initial, MERIT, Map.of(GRADES, pdf("ocjene.pdf")), Set.of());
        long audits = count("audit_log");
        execute("ALTER TABLE audit_log ADD CONSTRAINT zabrani_status CHECK (akcija <> 'STATUS_CHANGE')");
        var error = assertThrows(SQLException.class, () -> service.submit(actor, COMPETITION));
        assertEquals("23513", error.getSQLState());
        assertUnchanged(saved, audits);

        execute("ALTER TABLE audit_log DROP CONSTRAINT zabrani_status");
        var submitted = service.submit(actor, COMPETITION);
        assertEquals(saved.application().getId(), submitted.getId());
        var committed = new ApplicationDao().findById(keeper, submitted.getId()).orElseThrow();
        assertEquals(StatusPrijave.PODNESENA, committed.getStatus());
        assertEquals(audits + 1, count("audit_log"));
    }

    private void assertSubmissionRejected(ApplicationDraft draft, String reason) throws SQLException {
        long audits = count("audit_log");
        var error = assertThrows(IllegalArgumentException.class, () -> service.submit(actor, COMPETITION));
        assertTrue(error.getMessage().contains(reason), error::getMessage);
        assertUnchanged(draft, audits);
    }

    private void assertUnchanged(ApplicationDraft saved, long audits) throws SQLException {
        var current = service.open(actor, COMPETITION);
        var app = current.application();
        assertEquals(1, count("prijave"));
        assertEquals(saved.application().getId(), app.getId());
        assertEquals(saved.application().getAzuriranAt(), app.getAzuriranAt());
        assertEquals(saved.application().getKategorijaId(), app.getKategorijaId());
        assertEquals(saved.application().getFakultetSnapshot(), app.getFakultetSnapshot());
        assertEquals(StatusPrijave.DRAFT, app.getStatus());
        assertNull(app.getBrojProtokola());
        assertNull(app.getVrijemeZaprimanja());
        assertEquals(Contact.from(saved.student()), Contact.from(current.student()));
        assertEquals(saved.members(), current.members());
        assertEquals(saved.documents(), current.documents());
        assertEquals(audits, count("audit_log"));
    }

    private ApplicationDraft save(ApplicationDraft draft, long category, Map<Slot, Path> uploads, Set<Slot> removals)
            throws SQLException {
        return service.save(actor, changes(draft, category, uploads, removals));
    }

    private Changes changes(ApplicationDraft draft, long category, Map<Slot, Path> uploads, Set<Slot> removals) {
        var app = draft.application();
        return new Changes(COMPETITION, category, app.getId(), app.getAzuriranAt(), draft.student().getAzuriranAt(),
                Contact.from(draft.student()), STUDIES, draft.members(), uploads, removals);
    }

    private Path pdf(String name) throws IOException {
        Path path = directory.resolve(name);
        try (var document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(path.toFile());
        }
        return path;
    }

    private Set<Path> storedFiles() throws IOException {
        try (var paths = Files.walk(storage)) {
            return paths.filter(Files::isRegularFile).collect(Collectors.toSet());
        }
    }

    private long count(String table) throws SQLException {
        try (var statement = keeper.createStatement(); var rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            assertTrue(rows.next());
            return rows.getLong(1);
        }
    }

    private void execute(String sql) throws SQLException {
        try (var statement = keeper.createStatement()) {
            statement.execute(sql);
        }
    }
}
