package org.example.dao;

import org.example.model.AkcijaAuditLog;
import org.example.model.Appeal;
import org.example.model.Application;
import org.example.model.ApplicationDocument;
import org.example.model.Assignment;
import org.example.model.AuditLog;
import org.example.model.CiklusStudija;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Kriterij;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.Role;
import org.example.model.ScoreItem;
import org.example.model.StatusDodjele;
import org.example.model.StatusDokumenta;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.model.StatusUgovora;
import org.example.model.StatusZalbe;
import org.example.model.Student;
import org.example.model.TipKriterija;
import org.example.model.Ugovor;
import org.example.service.Ranking.TieBreaker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Run against a local MySQL instance initialized with db/schema.sql and db/triggers.sql. */
@Tag("integration")
@EnabledIfSystemProperty(named = "estipendija.test.dao.port", matches = "[0-9]+")
class DaoIntegrationTest {
    private final UserDao users = new UserDao();
    private final CandidateDao candidates = new CandidateDao();
    private final CompetitionDao competitions = new CompetitionDao();
    private final CategoryDao categories = new CategoryDao();
    private final CriterionDao criteria = new CriterionDao();
    private final ApplicationDao applications = new ApplicationDao();
    private final DocumentDao documents = new DocumentDao();
    private final ScoreDao scores = new ScoreDao();
    private final AssignmentDao assignments = new AssignmentDao();
    private final AppealDao appeals = new AppealDao();
    private final AuditDao audit = new AuditDao();
    private final ContractDao contracts = new ContractDao();
    private Connection connection;

    @BeforeEach
    void openTransaction() throws SQLException {
        int port = Integer.parseInt(
                System.getProperty("estipendija.test.dao.port")
        );

        String database = System.getProperty(
                "estipendija.test.dao.database"
        );

        if (database == null || database.isBlank()) {
            throw new IllegalArgumentException(
                    "Morate navesti posebnu testnu bazu "
                            + "pomoću estipendija.test.dao.database."
            );
        }

        if (!database.matches("[a-zA-Z0-9_]+")) {
            throw new IllegalArgumentException(
                    "Neispravan naziv testne baze."
            );
        }

        if (database.equalsIgnoreCase("estipendija")) {
            throw new IllegalArgumentException(
                    "Integracijski testovi ne smiju koristiti "
                            + "glavnu bazu estipendija."
            );
        }
        String url = "jdbc:mysql://127.0.0.1:" + port
                + "/" + database
                + "?connectionTimeZone=UTC"
                + "&forceConnectionTimeZoneToSession=true";

        connection = DriverManager.getConnection(
                url,
                System.getenv().getOrDefault(
                        "VES_DAO_TEST_USER", "root"
                ),
                System.getenv().getOrDefault(
                        "VES_DAO_TEST_PASSWORD", ""
                )
        );

        connection.setAutoCommit(false);
    }


    @AfterEach
    void rollBack() throws SQLException {
        if (connection != null) {
            try (Connection transaction = connection) {
                transaction.rollback();
            }
        }
    }

    @Test
    void readsExistingUserAndStudentModelsAndKeepsAuditHistory() throws SQLException {
        long userId = insertUser("student", Role.STUDENT);
        var account = users.findById(connection, userId).orElseThrow();
        assertEquals(Role.STUDENT, account.role());
        assertNull(account.user().getLozinkaHash());
        assertTrue(users.findById(connection, 0).isEmpty());

        Student candidate = insertCandidate(userId);
        assertEquals(candidate.getId(), candidates.findByJmbg(connection, candidate.getJmbg()).orElseThrow().getId());
        assertNull(candidates.findById(connection, candidate.getId()).orElseThrow().getCiklusStudija());
        candidate.setTelefon("060-000-0024");
        candidates.update(connection, userId, candidate);
        assertEquals(candidate.getTelefon(), new StudentDao().findByUserId(connection, userId).orElseThrow().getTelefon());

        AuditLog event = new AuditLog(userId, null, AkcijaAuditLog.UPDATE, "studenti", candidate.getId());
        event.setNovaVrijednost("{\"telefon\":\"060-000-0024\"}");
        event.setOpis("Profil D'Amico");
        event.setIpAdresa("127.0.0.1");
        long eventId = audit.insert(connection, event);
        AuditLog saved = audit.findById(connection, eventId).orElseThrow();
        assertEquals(event.getOpis(), saved.getOpis());
        assertEquals("STUDENT", saved.getUlogaSnapshot());
        assertNotNull(saved.getVrijemeAkcije());
        assertTrue(saved.getNovaVrijednost().contains(candidate.getTelefon()));
        assertEquals(eventId, audit.findByEntity(connection, "studenti", candidate.getId()).getFirst().getId());
        audit.log(connection, null, "OTHER", "VES-24", null, "Provjera");
        assertEquals("SISTEM", audit.findByEntity(connection, "VES-24", null).getFirst().getUlogaSnapshot());
    }

    @Test
    void auditSearchReturnsSnapshotAndJsonForMatchingEventOnMysql() throws SQLException {
        long admin = insertUser("audit157", Role.ADMIN);
        var event = new AuditLog(admin, null, AkcijaAuditLog.UPDATE, "zahtjevi_dokumenata", 42L);
        event.setStaraVrijednost("{\"aktivan\":false}");
        event.setNovaVrijednost("{\"aktivan\":true}");
        event.setOpis("Aktiviran zahtjev");
        event.setIpAdresa("127.0.0.1");
        long id = audit.insert(connection, event);
        var saved = audit.findById(connection, id).orElseThrow();
        audit.log(connection, admin, "UPDATE", "zahtjeviXdokumenata", 43L, "Drugi entitet");

        var filter = new AuditLogDao.Filter("UPDATE", "vi_dok", "audit157", saved.getVrijemeAkcije(), null);
        var rows = new AuditLogDao().find(connection, filter, 500);
        assertEquals(1, rows.size());
        var row = rows.getFirst();
        assertEquals(id, row.id());
        assertEquals(saved.getVrijemeAkcije(), row.time());
        assertEquals("ADMIN", row.role());
        assertEquals("UPDATE", row.action());
        assertEquals(event.getEntitet(), row.entity());
        assertEquals(event.getEntitetId(), row.entityId());
        assertEquals(event.getOpis(), row.description());
        assertEquals(event.getIpAdresa(), row.ip());
        assertEquals(saved.getStaraVrijednost(), row.oldValue());
        assertEquals(saved.getNovaVrijednost(), row.newValue());
    }

    @Test
    void categoryOverridesCompetitionRulesAsSoonAsItsOwnRulesAreDefined() throws SQLException {
        long admin = insertUser("tie159", Role.ADMIN);
        long competition = insertCompetition(admin, StatusKonkursa.NACRT).getId();
        long category = insertCategory(competition, "Uspjeh").getId();
        var overview = new TieBreakDao();
        var ranking = new RankingDao();
        String insert = """
                INSERT INTO pravila_izjednacenja (konkurs_id, kategorija_id, prioritet, pravilo)
                VALUES (?, ?, ?, ?)
                """;
        assertTrue(overview.findRules(connection, competition).isEmpty());
        executeFixture(insert, competition, null, 1, "VISI_PROSJEK");
        assertEquals(List.of(TieBreaker.VISI_PROSJEK), ranking.findTieBreakers(connection, competition, category));

        executeFixture(insert, competition, category, 2, "VISA_GODINA_STUDIJA");
        executeFixture(insert, competition, category, 1, "NIZI_PRIHOD_PO_CLANU");
        assertEquals(List.of(
                new TieBreakDao.Rule(competition, null, null, 1, "VISI_PROSJEK"),
                new TieBreakDao.Rule(competition, category, "Uspjeh", 1, "NIZI_PRIHOD_PO_CLANU"),
                new TieBreakDao.Rule(competition, category, "Uspjeh", 2, "VISA_GODINA_STUDIJA")
        ), overview.findRules(connection, competition));
        assertEquals(List.of(TieBreaker.NIZI_PRIHOD_PO_CLANU, TieBreaker.VISA_GODINA_STUDIJA),
                ranking.findTieBreakers(connection, competition, category));
    }

    @Test
    void managesCompetitionConfigurationAndFiltersActiveCriteriaByScope() throws SQLException {
        long admin = insertUser("admin", Role.ADMIN);
        Konkurs competition = insertCompetition(admin, StatusKonkursa.NACRT);
        long competitionId = competition.getId();
        assertEquals("Konkurs D'Amico", competitions.findById(connection, competitionId).orElseThrow().getNaziv());
        assertTrue(competitions.findAll(connection).stream().anyMatch(item -> item.getId() == competitionId));
        Kategorija category = insertCategory(competitionId, "Prvi ciklus");
        Kategorija other = insertCategory(competitionId, "Drugi ciklus");
        category.setMinProsjek(new BigDecimal("8.50"));
        assertTrue(categories.update(connection, category));
        assertEquals(category.getMinProsjek(), categories.findById(connection, category.getId()).orElseThrow().getMinProsjek());
        assertEquals(2, categories.findByCompetitionId(connection, competitionId).size());

        long global = insertCriterion(competitionId, null, "Opći kriterij");
        long scoped = insertCriterion(competitionId, category.getId(), "Kriterij kategorije");
        long foreign = insertCriterion(competitionId, other.getId(), "Druga kategorija");
        Kriterij editable = criteria.findById(connection, scoped).orElseThrow();
        editable.setOpis("Izmijenjeno");
        assertTrue(criteria.update(connection, editable));
        assertNull(criteria.findById(connection, global).orElseThrow().getKategorijaId());
        assertEquals(List.of(global, scoped), criteria.findActiveForCategory(connection, competitionId, category.getId())
                .stream().map(Kriterij::getId).toList());
        assertTrue(criteria.findActiveForCategory(connection, competitionId, 0).isEmpty());
        assertTrue(criteria.deactivate(connection, scoped));
        assertFalse(criteria.deactivate(connection, scoped));
        assertEquals(3, criteria.findByCompetitionId(connection, competitionId).size());
        assertTrue(criteria.delete(connection, foreign));
        assertTrue(categories.delete(connection, other.getId()));

        competition.setStatus(StatusKonkursa.OTVOREN);
        competition.setIzmijenioKorisnikId(admin);
        assertTrue(competitions.update(connection, competition, StatusKonkursa.NACRT));
        assertFalse(competitions.update(connection, competition, StatusKonkursa.NACRT));
        assertTrue(competitions.findByStatus(connection, StatusKonkursa.OTVOREN).stream()
                .anyMatch(item -> item.getId() == competitionId));
        assertFalse(competitions.deleteDraft(connection, competitionId));
        assertTrue(competitions.deleteDraft(connection, insertCompetition(admin, StatusKonkursa.NACRT).getId()));
    }

    @Test
    void submitsDraftWithDatabaseProtocolAndPreventsStaleUpdates() throws SQLException {
        Fixture fixture = insertDraft();
        long id = fixture.application().getId();
        Application draft = applications.findById(connection, id).orElseThrow();
        assertEquals(StatusPrijave.DRAFT, draft.getStatus());
        assertNull(draft.getBrojProtokola());
        assertNull(draft.getGodinaStudijaSnapshot());
        Savepoint beforeDelete = connection.setSavepoint();
        assertTrue(applications.deleteDraft(connection, id));
        assertTrue(applications.findById(connection, id).isEmpty());
        connection.rollback(beforeDelete);

        submit(fixture);
        Application submitted = applications.findByStudentAndCompetition(connection, draft.getStudentId(), draft.getKonkursId())
                .orElseThrow();
        assertEquals(CiklusStudija.I, submitted.getCiklusStudijaSnapshot());
        assertEquals(StatusPrijave.PODNESENA, submitted.getStatus());
        assertNotNull(submitted.getBrojProtokola());
        assertNotNull(submitted.getVrijemeZaprimanja());
        assertEquals(id, applications.findByStudentId(connection, draft.getStudentId()).getFirst().getId());
        assertEquals(id, applications.findByCompetitionId(connection, draft.getKonkursId()).getFirst().getId());
        assertFalse(applications.updateStatus(connection, id, StatusPrijave.DRAFT, StatusPrijave.PODNESENA));
        assertFalse(applications.updateDetails(connection, draft));
        assertFalse(applications.deleteDraft(connection, id));
        assertEquals(AkcijaAuditLog.STATUS_CHANGE, audit.findByEntity(connection, "prijave", id).getFirst().getAkcija());
    }

    @Test
    void storesAndReviewsDocumentWithItsMetadataAndRollsBackRelatedWrites() throws SQLException {
        Fixture fixture = insertDraft();
        long applicationId = fixture.application().getId();
        RequiredDocument requirement = new RequiredDocument(fixture.competition().getId(), null, 1, true,
                null, null, null, 2_000L, OdnosiSeNa.STUDENT, null, true);
        requirement.setId(documents.insertRequirement(connection, requirement));
        requirement.setNapomena("Ovjerena kopija");
        assertTrue(documents.updateRequirement(connection, requirement));
        assertEquals(requirement.getNapomena(), documents.findRequirementById(connection, requirement.getId()).orElseThrow().getNapomena());
        assertNull(documents.findRequirementsByCompetitionId(connection, fixture.competition().getId()).getFirst().getGodinaOd());
        RequiredDocument optional = new RequiredDocument(fixture.competition().getId(), null, 2, false,
                null, null, null, null, OdnosiSeNa.STUDENT, null, true);
        assertTrue(documents.deleteRequirement(connection, documents.insertRequirement(connection, optional)));

        Savepoint beforeUpload = connection.setSavepoint();
        long rolledBackPdf = insertPdf(fixture.studentUser(), "temporary");
        long rolledBackDocument = documents.insert(connection, new ApplicationDocument(applicationId, requirement.getId(), null, rolledBackPdf));
        connection.rollback(beforeUpload);
        assertTrue(documents.findPdfById(connection, rolledBackPdf).isEmpty());
        assertTrue(documents.findById(connection, rolledBackDocument).isEmpty());

        long pdfId = insertPdf(fixture.studentUser(), "application");
        long documentId = documents.insert(connection, new ApplicationDocument(applicationId, requirement.getId(), null, pdfId));
        assertEquals("Dokument D'Amico.pdf", documents.findPdfById(connection, pdfId).orElseThrow().originalName());
        assertNull(documents.findById(connection, documentId).orElseThrow().getPregledanoAt());
        submit(fixture);
        assign(fixture);
        assertTrue(documents.review(connection, documentId, StatusDokumenta.DOPUNA_TRAZENA, "Nedostaje ovjera", fixture.reviewer()));
        assertFalse(documents.review(connection, documentId, StatusDokumenta.ODOBREN, null, fixture.reviewer()));
        ApplicationDocument reviewed = documents.findByApplicationId(connection, applicationId).getFirst();
        assertEquals(StatusDokumenta.DOPUNA_TRAZENA, reviewed.getStatus());
        assertEquals(fixture.reviewer(), reviewed.getPregledaoKorisnikId());
        assertNotNull(reviewed.getPregledanoAt());
        Application supplement = applications.findById(connection, applicationId).orElseThrow();
        assertEquals(StatusPrijave.DOPUNA_TRAZENA, supplement.getStatus());
        assertFalse(applications.updateDetails(connection, fixture.application()));
        supplement.setProsjekOcjenaSnapshot(new BigDecimal("9.00"));
        assertTrue(applications.updateDetails(connection, supplement));
    }

    @Test
    void ves52RequestsSupplementAndPreservesBothDocumentVersions() throws SQLException {
        Fixture fixture = insertDraft();
        long applicationId = fixture.application().getId();
        long studentId = fixture.application().getStudentId();
        var requests = new SupplementRequestDao();

        var requirement = new RequiredDocument(fixture.competition().getId(), null, 1, true,
                null, null, null, 2_000L, OdnosiSeNa.STUDENT, null, true);
        long requirementId = documents.insertRequirement(connection, requirement);
        long first = documents.insert(connection, new ApplicationDocument(applicationId, requirementId, null,
                insertPdf(fixture.studentUser(), "ves52-first")));
        var secondDocument = new ApplicationDocument(applicationId, requirementId, null,
                insertPdf(fixture.studentUser(), "ves52-second"));
        secondDocument.setRedniBroj(2);
        long second = documents.insert(connection, secondDocument);
        submit(fixture);
        assign(fixture);
        String protocol = applications.findById(connection, applicationId).orElseThrow().getBrojProtokola();

        assertTrue(requests.lockContext(connection, applicationId, fixture.admin()).isEmpty());
        var context = requests.lockContext(connection, applicationId, fixture.reviewer()).orElseThrow();
        assertEquals(StatusPrijave.PODNESENA, context.applicationStatus());
        assertEquals(StatusKonkursa.ZATVOREN, context.competitionStatus());
        assertNotNull(context.deadline());

        assertTrue(documents.lockPendingLatestForReview(connection, applicationId, first));
        assertTrue(documents.review(connection, first, StatusDokumenta.DOPUNA_TRAZENA, "Nova ovjera", fixture.reviewer()));
        assertTrue(documents.review(connection, second, StatusDokumenta.DOPUNA_TRAZENA, "Čitljiviji PDF", fixture.reviewer()));
        assertEquals(StatusPrijave.DOPUNA_TRAZENA, requests.currentStatus(connection, applicationId).orElseThrow());
        assertFalse(documents.lockPendingLatestForReview(connection, applicationId, first));
        var visible = requests.findForStudent(connection, studentId);
        assertEquals(2, visible.size());
        assertTrue(visible.stream().anyMatch(r -> r.documentId() == first && r.reason().equals("Nova ovjera")));
        assertTrue(requests.findForStudent(connection, Long.MAX_VALUE).isEmpty());
        assertTrue(requests.lockReplacement(connection, Long.MAX_VALUE, first).isEmpty());

        for (long previousId : List.of(first, second)) {
            var item = requests.lockReplacement(connection, studentId, previousId).orElseThrow();
            var newDocument = new ApplicationDocument(item.applicationId(), item.requirementId(), item.memberId(),
                    insertPdf(fixture.studentUser(), "ves52-replacement-" + previousId));
            newDocument.setRedniBroj(item.number());
            newDocument.setVerzija(item.version() + 1);
            long newId = documents.insert(connection, newDocument);
            var previous = documents.findById(connection, previousId).orElseThrow();
            assertEquals(StatusDokumenta.DOPUNA_TRAZENA, previous.getStatus());
            assertNotNull(previous.getNapomenaKomisije());
            var replacement = documents.findById(connection, newId).orElseThrow();
            assertEquals(StatusDokumenta.NA_CEKANJU, replacement.getStatus());
            assertEquals(2, replacement.getVerzija());
            assertNull(replacement.getNapomenaKomisije());
            assertTrue(requests.lockReplacement(connection, studentId, previousId).isEmpty());
            assertTrue(documents.lockPendingLatestForReview(connection, applicationId, newId));
            assertEquals(previousId == first, requests.hasOutstanding(connection, applicationId));
        }
        assertTrue(requests.findForStudent(connection, studentId).isEmpty());
        assertTrue(applications.updateStatus(connection, applicationId, StatusPrijave.DOPUNA_TRAZENA, StatusPrijave.U_PROVJERI));
        assertEquals(protocol, applications.findById(connection, applicationId).orElseThrow().getBrojProtokola());
        assertTrue(audit.findByEntity(connection, "dokumenti_prijave", first).stream()
                .anyMatch(event -> event.getAkcija() == AkcijaAuditLog.DOCUMENT_REVIEW));
    }

    @Test
    void ves51ApprovalAndRejectionRecordReviewerTimeAndAudit() throws SQLException {
        Fixture fixture = insertDraft();
        long applicationId = fixture.application().getId();
        RequiredDocument requirement = new RequiredDocument(fixture.competition().getId(), null, 1, true,
                null, null, null, 2_000L, OdnosiSeNa.STUDENT, null, true);
        long requirementId = documents.insertRequirement(connection, requirement);
        long approvedId = documents.insert(connection, new ApplicationDocument(applicationId, requirementId,
                null, insertPdf(fixture.studentUser(), "ves51-approve")));
        var rejected = new ApplicationDocument(applicationId, requirementId, null,
                insertPdf(fixture.studentUser(), "ves51-reject"));
        rejected.setRedniBroj(2);
        long rejectedId = documents.insert(connection, rejected);
        submit(fixture);
        assign(fixture);
        assertTrue(assignments.lockDecisionAccess(connection, applicationId, fixture.reviewer()));
        assertTrue(documents.lockPendingLatestForReview(connection, applicationId, approvedId));
        assertThrows(SQLException.class, () ->
                documents.review(connection, rejectedId, StatusDokumenta.ODBIJEN, null, fixture.reviewer()));
        assertTrue(documents.review(connection, approvedId, StatusDokumenta.ODOBREN, null, fixture.reviewer()));
        assertTrue(documents.review(connection, rejectedId, StatusDokumenta.ODBIJEN, "Nedostaje ovjera", fixture.reviewer()));
        assertFalse(documents.lockPendingLatestForReview(connection, applicationId, approvedId));
        assertFalse(documents.review(connection, approvedId, StatusDokumenta.ODBIJEN, "Nova odluka", fixture.reviewer()));
        var approved = documents.findById(connection, approvedId).orElseThrow();
        var declined = documents.findById(connection, rejectedId).orElseThrow();
        assertEquals(StatusDokumenta.ODOBREN, approved.getStatus());
        assertEquals(StatusDokumenta.ODBIJEN, declined.getStatus());
        assertNotNull(approved.getPregledanoAt());
        assertNotNull(declined.getPregledanoAt());
        assertEquals(fixture.reviewer(), declined.getPregledaoKorisnikId());
        assertEquals("Nedostaje ovjera", declined.getNapomenaKomisije());
        try (var statement = connection.prepareStatement("""
                SELECT COUNT(*) FROM audit_log
                WHERE akcija='DOCUMENT_REVIEW' AND entitet='dokumenti_prijave' AND entitet_id IN (?,?)
                """)) {
            statement.setLong(1, approvedId);
            statement.setLong(2, rejectedId);
            try (var rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(2, rows.getInt(1));
            }
        }
        var previews = documents.findPreviewEntries(connection, applicationId);
        assertEquals(2, previews.size());
        assertTrue(previews.stream().allMatch(p -> p.latest() && p.reviewedAt() != null));
    }

    @Test
    void updatesAssignmentAndPreservesManualScoreDuringRecalculation() throws SQLException {
        Fixture fixture = insertDraft();
        submit(fixture);
        long assignmentId = assign(fixture);
        long applicationId = fixture.application().getId();
        assertEquals(assignmentId, assignments.findByApplicationId(connection, applicationId).orElseThrow().getId());
        assertEquals(assignmentId, assignments.findByReviewerId(connection, fixture.reviewer()).getFirst().getId());
        assertTrue(assignments.updateStatus(connection, assignmentId, fixture.reviewer(), StatusDodjele.DODIJELJENA,
                StatusDodjele.U_OBRADI, null));

        long criterionId = insertCriterion(fixture.competition().getId(), fixture.application().getKategorijaId(), "Prosjek");
        long scoreId = scores.insert(connection, new ScoreItem(applicationId, criterionId, null, new BigDecimal("8.00")));
        assertNull(scores.findById(connection, scoreId).orElseThrow().getUlaznaVrijednost());
        assertThrows(SQLException.class, () -> scores.updateAutomatic(connection, scoreId, null, new BigDecimal("21.00")));
        assertTrue(scores.correct(connection, scoreId, new BigDecimal("9.00"), "Ručna provjera", fixture.reviewer()));
        assertTrue(scores.updateAutomatic(connection, scoreId, new BigDecimal("7.50"), new BigDecimal("7.50")));
        ScoreItem score = scores.findByApplicationAndCriterion(connection, applicationId, criterionId).orElseThrow();
        assertEquals(new BigDecimal("7.50"), score.getAutomatskiBodovi());
        assertEquals(new BigDecimal("9.00"), score.getKonacniBodovi());
        assertEquals(fixture.reviewer(), score.getKorigovaoKorisnikId());
        assertNotNull(score.getKorigovanoAt());
        assertEquals(scoreId, scores.findByApplicationId(connection, applicationId).getFirst().getId());
        assertEquals(AkcijaAuditLog.SCORE_OVERRIDE, audit.findByEntity(connection, "bodovi_prijave", scoreId).getFirst().getAkcija());

        assertTrue(assignments.updateStatus(connection, assignmentId, fixture.reviewer(), StatusDodjele.U_OBRADI,
                StatusDodjele.ZAVRSENA, "Obrađeno"));
        assertNotNull(assignments.findById(connection, assignmentId).orElseThrow().getZavrsenoAt());
        long replacement = insertUser("replacement", Role.KOMISIJA);
        appointReviewer(fixture.competition().getId(), replacement);
        assertTrue(assignments.reassign(connection, assignmentId, fixture.reviewer(), replacement, fixture.admin(), "Zamjena"));
        assertFalse(assignments.updateStatus(connection, assignmentId, fixture.reviewer(), StatusDodjele.DODIJELJENA,
                StatusDodjele.U_OBRADI, null));
        assertNull(assignments.findById(connection, assignmentId).orElseThrow().getZavrsenoAt());
    }

    @Nested
    class ManualScoreCorrections {
        private static final BigDecimal AUTOMATIC = new BigDecimal("8.00");
        private static final BigDecimal CORRECTED = new BigDecimal("12.75");
        private static final String REASON = "Provjeren je dodatni dokaz.";
        private Fixture fixture;
        private long assignmentId;
        private long scoreId;

        @BeforeEach
        void prepareAssignedScore() throws SQLException {
            fixture = insertDraft();
            submit(fixture);
            assignmentId = assign(fixture);
            long criterion = insertCriterion(fixture.competition().getId(), fixture.application().getKategorijaId(),
                    "Prosjek");
            scoreId = scores.insert(connection, new ScoreItem(fixture.application().getId(), criterion, null, AUTOMATIC));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\t\n"})
        void correctionRequiresNonBlankReason(String reason) throws SQLException {
            var error = assertThrows(SQLException.class,
                    () -> scores.correct(connection, scoreId, CORRECTED, reason, fixture.reviewer()));
            assertEquals(3819, error.getErrorCode(), error::getMessage);
            assertUnchanged();
        }

        @ParameterizedTest
        @ValueSource(strings = {"0.00", "20.00"})
        void acceptsZeroAndCriterionMaximum(BigDecimal points) throws SQLException {
            assertTrue(scores.correct(connection, scoreId, points, REASON, fixture.reviewer()));
            var saved = scores.findById(connection, scoreId).orElseThrow();
            assertTrue(saved.isJeRucnoKorigovano());
            assertEquals(AUTOMATIC, saved.getAutomatskiBodovi());
            assertEquals(points, saved.getKorigovaniBodovi());
            assertEquals(points, saved.getKonacniBodovi());
            assertEquals(REASON, saved.getObrazlozenjeKorekcije());
            assertEquals(fixture.reviewer(), saved.getKorigovaoKorisnikId());
            assertNotNull(saved.getKorigovanoAt());
            assertEquals(List.of(new Change(AUTOMATIC, points, REASON, fixture.reviewer(), saved.getKorigovanoAt())),
                    history());
        }

        @ParameterizedTest
        @ValueSource(strings = {"-0.01", "20.01"})
        void rejectsPointsOutsideCriterionRange(BigDecimal points) throws SQLException {
            var error = assertThrows(SQLException.class,
                    () -> scores.correct(connection, scoreId, points, REASON, fixture.reviewer()));
            assertEquals("45000", error.getSQLState());
            assertUnchanged();
        }

        @Test
        void adminStudentAndUnassignedCommitteeMemberCannotCorrect() throws SQLException {
            long other = insertUser("other", Role.KOMISIJA);
            appointReviewer(fixture.competition().getId(), other);
            for (long user : List.of(fixture.admin(), fixture.studentUser(), other)) {
                assertDenied(user);
            }
            assertUnchanged();
        }

        @Test
        void inactiveAccountCannotUseExistingAssignment() throws SQLException {
            assertTrue(users.deactivate(connection, fixture.reviewer()));
            assertDenied(fixture.reviewer());
            assertUnchanged();
        }

        @Test
        void revokedCommitteeMembershipInvalidatesExistingAssignment() throws SQLException {
            executeFixture("UPDATE clanovi_komisije_konkursa SET aktivan = FALSE WHERE konkurs_id = ? AND korisnik_id = ?",
                    fixture.competition().getId(), fixture.reviewer());
            assertDenied(fixture.reviewer());
            assertUnchanged();
        }

        @ParameterizedTest
        @EnumSource(value = StatusDodjele.class, names = {"OTKAZANA", "ZAVRSENA"})
        void inactiveAssignmentCannotBeUsedForCorrection(StatusDodjele status) throws SQLException {
            assertTrue(assignments.updateStatus(connection, assignmentId, fixture.reviewer(),
                    StatusDodjele.DODIJELJENA, StatusDodjele.U_OBRADI, null));
            assertTrue(assignments.updateStatus(connection, assignmentId, fixture.reviewer(),
                    StatusDodjele.U_OBRADI, status, "Zatvorena dodjela"));
            assertDenied(fixture.reviewer());
            assertUnchanged();
        }

        @Test
        void successiveReviewersRecordPreviousFinalScoreAndPreserveEarlierHistory() throws SQLException {
            assertTrue(scores.correct(connection, scoreId, CORRECTED, REASON, fixture.reviewer()));
            var first = scores.findById(connection, scoreId).orElseThrow();
            long next = insertUser("replacement", Role.KOMISIJA);
            appointReviewer(fixture.competition().getId(), next);
            assertTrue(assignments.reassign(connection, assignmentId, fixture.reviewer(), next, fixture.admin(), "Zamjena"));
            assertDenied(fixture.reviewer());

            var revised = new BigDecimal("10.25");
            String reason = "Uklonjeni duplo obračunati bodovi.";
            assertTrue(scores.correct(connection, scoreId, revised, reason, next));
            var second = scores.findById(connection, scoreId).orElseThrow();
            assertEquals(revised, second.getKonacniBodovi());
            assertEquals(AUTOMATIC, second.getAutomatskiBodovi());
            assertEquals(List.of(
                    new Change(AUTOMATIC, CORRECTED, REASON, fixture.reviewer(), first.getKorigovanoAt()),
                    new Change(CORRECTED, revised, reason, next, second.getKorigovanoAt())), history());
            var events = audit.findByEntity(connection, "bodovi_prijave", scoreId);
            assertEquals(2, events.size());
            assertTrue(events.stream().allMatch(event -> event.getAkcija() == AkcijaAuditLog.SCORE_OVERRIDE));
            assertEquals(List.of(next, fixture.reviewer()), events.stream().map(AuditLog::getKorisnikId).toList());
        }

        @Test
        void correctionOnInitialInsertRecordsAutomaticPointsAsPreviousValue() throws SQLException {
            long criterion = insertCriterion(fixture.competition().getId(), fixture.application().getKategorijaId(),
                    "Dodatni kriterij");
            long inserted = insertFixture("""
                    INSERT INTO bodovi_prijave (prijava_id, kriterij_id, automatski_bodovi, korigovani_bodovi,
                        konacni_bodovi, je_rucno_korigovano, obrazlozenje_korekcije, korigovao_korisnik_id)
                    VALUES (?, ?, ?, ?, ?, TRUE, ?, ?)
                    """, fixture.application().getId(), criterion, AUTOMATIC, CORRECTED, CORRECTED, REASON,
                    fixture.reviewer());
            var saved = scores.findById(connection, inserted).orElseThrow();
            assertEquals(List.of(new Change(AUTOMATIC, CORRECTED, REASON, fixture.reviewer(), saved.getKorigovanoAt())),
                    historyFor(inserted));
            assertTrue(history().isEmpty());
        }

        @Test
        void recalculationDoesNotAddHistoryButChangedExplanationDoes() throws SQLException {
            assertTrue(scores.correct(connection, scoreId, CORRECTED, REASON, fixture.reviewer()));
            var original = history();
            assertTrue(scores.updateAutomatic(connection, scoreId, null, new BigDecimal("9.25")));
            assertEquals(original, history());

            String reason = "Dopunjeno obrazloženje nakon provjere.";
            assertTrue(scores.correct(connection, scoreId, CORRECTED, reason, fixture.reviewer()));
            var changes = history();
            assertEquals(2, changes.size());
            assertEquals(original.getFirst(), changes.getFirst());
            assertEquals(CORRECTED, changes.getLast().previous());
            assertEquals(CORRECTED, changes.getLast().current());
            assertEquals(reason, changes.getLast().reason());
        }

        @Test
        void historyCannotBeEditedDeletedOrRemovedThroughParentScore() throws SQLException {
            assertTrue(scores.correct(connection, scoreId, CORRECTED, REASON, fixture.reviewer()));
            var original = history();
            assertEquals(1, original.size());
            for (var sql : List.of(
                    "UPDATE historija_korekcija SET novi_bodovi = 1 WHERE bodovna_stavka_id = ?",
                    "DELETE FROM historija_korekcija WHERE bodovna_stavka_id = ?",
                    """
                    UPDATE bodovi_prijave SET je_rucno_korigovano = FALSE, konacni_bodovi = automatski_bodovi,
                        korigovani_bodovi = NULL, obrazlozenje_korekcije = NULL,
                        korigovao_korisnik_id = NULL, korigovano_at = NULL WHERE id = ?
                    """,
                    "DELETE FROM bodovi_prijave WHERE id = ?")) {
                var error = assertThrows(SQLException.class, () -> executeFixture(sql, scoreId), sql);
                assertEquals("45000", error.getSQLState(), sql);
                assertEquals(original, history());
            }
            assertEquals(CORRECTED, scores.findById(connection, scoreId).orElseThrow().getKonacniBodovi());
        }

        private void assertDenied(long userId) {
            var error = assertThrows(SQLException.class,
                    () -> scores.correct(connection, scoreId, CORRECTED, REASON, userId));
            assertEquals("45000", error.getSQLState(), error::getMessage);
        }

        private void assertUnchanged() throws SQLException {
            var saved = scores.findById(connection, scoreId).orElseThrow();
            assertEquals(AUTOMATIC, saved.getKonacniBodovi());
            assertFalse(saved.isJeRucnoKorigovano());
            assertNull(saved.getKorigovaniBodovi());
            assertNull(saved.getKorigovaoKorisnikId());
            assertNull(saved.getKorigovanoAt());
            assertNull(saved.getObrazlozenjeKorekcije());
            assertTrue(history().isEmpty());
            assertTrue(audit.findByEntity(connection, "bodovi_prijave", scoreId).isEmpty());
        }

        private record Change(BigDecimal previous, BigDecimal current, String reason, long reviewer,
                              LocalDateTime changedAt) {}

        private List<Change> history() throws SQLException {
            return historyFor(scoreId);
        }

        private List<Change> historyFor(long id) throws SQLException {
            return JdbcQueries.findAll(connection, """
                    SELECT stari_bodovi, novi_bodovi, obrazlozenje, komisija_korisnik_id, promjena_at
                    FROM historija_korekcija WHERE bodovna_stavka_id = ? ORDER BY id
                    """, row -> new Change(row.getBigDecimal("stari_bodovi"), row.getBigDecimal("novi_bodovi"),
                    row.getString("obrazlozenje"), row.getLong("komisija_korisnik_id"),
                    row.getObject("promjena_at", LocalDateTime.class)), id);
        }
    }

    @Test
    void rankingTriggersRejectEmptyConfirmationSkippedConfirmationAndUnauthorizedPublication() throws SQLException {
        var fixture = insertDraft();
        submit(fixture);
        var rankings = new RankingDao();
        long empty = rankings.insertList(connection, fixture.application().getKategorijaId(), 1,
                "PRELIMINARNA", fixture.admin());
        var error = assertThrows(SQLException.class, () -> rankings.confirm(connection, empty, fixture.admin()));
        assertEquals("45000", error.getSQLState());

        var draft = insertRanking(fixture, 2, "KONACNA");
        assertRankingChangeRejected("UPDATE rang_liste SET status = 'OBJAVLJENA', objavio_korisnik_id = ? WHERE id = ?",
                fixture.admin(), draft.id());
        assertTrue(rankings.confirm(connection, draft.id(), fixture.admin()));
        assertRankingChangeRejected("UPDATE rang_liste SET status = 'NACRT' WHERE id = ?", draft.id());
        assertRankingChangeRejected("UPDATE rang_lista_stavke SET ukupno_bodova = 10 WHERE id = ?", draft.itemId());
        var denied = assertThrows(SQLException.class, () -> rankings.publish(connection, draft.id(), fixture.reviewer()));
        assertEquals("45000", denied.getSQLState());
        assertTrue(rankings.publish(connection, draft.id(), fixture.admin()));

        try (var ps = connection.prepareStatement("SELECT potvrdjeno_at, datum_objave FROM rang_liste WHERE id = ?")) {
            ps.setLong(1, draft.id());
            try (var row = ps.executeQuery()) {
                assertTrue(row.next());
                var confirmed = row.getObject("potvrdjeno_at", LocalDateTime.class);
                var published = row.getObject("datum_objave", LocalDateTime.class);
                assertNotNull(confirmed);
                assertNotNull(published);
                assertFalse(published.isBefore(confirmed));
            }
        }
        assertTrue(audit.findByEntity(connection, "rang_liste", draft.id()).stream()
                .anyMatch(event -> event.getAkcija() == AkcijaAuditLog.RANK_PUBLISH
                        && event.getKorisnikId() == fixture.admin()));
    }

    @Test
    void publishedRankingAndItsItemsRejectDirectChangesAndDeletion() throws SQLException {
        var fixture = insertDraft();
        submit(fixture);
        var published = publishRanking(fixture, 1, "KONACNA");
        var rankings = new RankingDao();
        var original = rankings.findItems(connection, published.id());
        assertEquals(1, original.size());

        assertRankingChangeRejected("UPDATE rang_liste SET status = 'POTVRDJENA' WHERE id = ?", published.id());
        assertRankingChangeRejected("UPDATE rang_lista_stavke SET ukupno_bodova = 99 WHERE id = ?", published.itemId());
        assertRankingChangeRejected("DELETE FROM rang_lista_stavke WHERE id = ?", published.itemId());
        assertRankingChangeRejected("DELETE FROM rang_liste WHERE id = ?", published.id());
        assertEquals(original, rankings.findItems(connection, published.id()));
        assertEquals("OBJAVLJENA", rankings.findLists(connection, fixture.application().getKategorijaId())
                .getFirst().status());
    }

    private void assertRankingChangeRejected(String sql, Object... values) {
        var error = assertThrows(SQLException.class, () -> executeFixture(sql, values));
        assertEquals("45000", error.getSQLState(), error::getMessage);
    }

    @Test
    void appealRequiresPublishedPreliminaryListAndIsUniquePerApplicationAndVersion() throws SQLException {
        var fixture = insertDraft();
        submit(fixture);
        assign(fixture);
        long applicationId = fixture.application().getId();
        var draft = insertRanking(fixture, 1, "PRELIMINARNA");
        var finalList = publishRanking(fixture, 2, "KONACNA");
        for (var invalid : List.of(draft, finalList)) {
            var error = assertThrows(SQLException.class, () -> appeals.insert(connection,
                    new Appeal(applicationId, invalid.id(), "Žalba na pogrešnu listu")));
            assertEquals("45000", error.getSQLState());
        }

        var first = publishRanking(fixture, 3, "PRELIMINARNA");
        long id = appeals.insert(connection, new Appeal(applicationId, first.id(), "Prva žalba"));
        var duplicate = assertThrows(SQLException.class, () -> appeals.insert(connection,
                new Appeal(applicationId, first.id(), "Druga žalba")));
        assertEquals(1062, duplicate.getErrorCode());
        assertEquals("Prva žalba", appeals.findById(connection, id).orElseThrow().getTekstZalbe());

        var next = publishRanking(fixture, 4, "PRELIMINARNA");
        long nextId = appeals.insert(connection, new Appeal(applicationId, next.id(), "Žalba na novu verziju"));
        assertEquals(List.of(id, nextId), appeals.findByApplicationId(connection, applicationId).stream()
                .map(Appeal::getId).toList());
    }

    @Test
    void appealIsAcceptedAtDeadlineAndRejectedOneSecondLater() throws SQLException {
        var fixture = insertDraft();
        submit(fixture);
        assign(fixture);
        long applicationId = fixture.application().getId();
        var first = publishRanking(fixture, 1, "PRELIMINARNA");
        var next = publishRanking(fixture, 2, "PRELIMINARNA");
        var deadline = fixture.competition().getRokZalbi();
        // Vrijeme mijenjamo samo na testnoj konekciji, bez čekanja na istek roka.
        try (var clock = connection.prepareStatement("SET SESSION timestamp = ?")) {
            clock.setLong(1, deadline.toEpochSecond(ZoneOffset.UTC));
            clock.execute();
            long id = appeals.insert(connection, new Appeal(applicationId, first.id(), "U roku"));
            assertEquals(deadline, appeals.findById(connection, id).orElseThrow().getPodnesenaAt());

            clock.setLong(1, deadline.plusSeconds(1).toEpochSecond(ZoneOffset.UTC));
            clock.execute();
            var late = assertThrows(SQLException.class, () -> appeals.insert(connection,
                    new Appeal(applicationId, next.id(), "Nakon isteka roka")));
            assertEquals("45000", late.getSQLState());
            assertTrue(appeals.findByRankListId(connection, next.id()).isEmpty());
        }
    }

    @Test
    void onlyAppointedReviewerCanRejectAndDecisionCannotBeRewritten() throws SQLException {
        var fixture = insertDraft();
        submit(fixture);
        assign(fixture);
        var list = publishRanking(fixture, 1, "PRELIMINARNA");
        long id = appeals.insert(connection, new Appeal(fixture.application().getId(), list.id(), "Provjera bodova"));
        long outsider = insertUser("outsider", Role.KOMISIJA);
        var denied = assertThrows(SQLException.class, () -> appeals.resolve(connection, id,
                StatusZalbe.ODBIJENA, "Bez ovlaštenja", outsider));
        assertEquals("45000", denied.getSQLState());
        assertEquals(StatusZalbe.PODNESENA, appeals.findById(connection, id).orElseThrow().getStatus());

        assertTrue(appeals.resolve(connection, id, StatusZalbe.ODBIJENA, "Bodovi su tačni.", fixture.reviewer()));
        var rewrite = assertThrows(SQLException.class, () -> executeFixture(
                "UPDATE zalbe SET status = 'USVOJENA', odluka_obrazlozenje = 'Izmjena' WHERE id = ?", id));
        assertEquals("45000", rewrite.getSQLState());
        var saved = appeals.findById(connection, id).orElseThrow();
        assertEquals(StatusZalbe.ODBIJENA, saved.getStatus());
        assertEquals("Bodovi su tačni.", saved.getOdlukaObrazlozenje());
        assertEquals(fixture.reviewer(), saved.getRijesioKorisnikId());
        assertNotNull(saved.getRijesenoAt());
    }

    @Test
    void decidesAppealAndCreatesContractOnlyForPublishedFinalList() throws SQLException {
        Fixture fixture = insertDraft();
        submit(fixture);
        assign(fixture);
        long applicationId = fixture.application().getId();
        Ranking preliminary = publishRanking(fixture, 1, "PRELIMINARNA");
        long appealId = appeals.insert(connection, new Appeal(applicationId, preliminary.id(), "Nedostaju bodovi"));
        assertNull(appeals.findById(connection, appealId).orElseThrow().getPrilogPdfId());
        assertEquals(appealId, appeals.findByApplicationId(connection, applicationId).getFirst().getId());
        assertTrue(appeals.startReview(connection, appealId));
        assertTrue(appeals.resolve(connection, appealId, StatusZalbe.USVOJENA, "Žalba usvojena", fixture.reviewer()));
        assertFalse(appeals.resolve(connection, appealId, StatusZalbe.ODBIJENA, "Zakašnjela izmjena", fixture.reviewer()));
        Appeal decided = appeals.findByRankListId(connection, preliminary.id()).getFirst();
        assertEquals(StatusZalbe.USVOJENA, decided.getStatus());
        assertNotNull(decided.getRijesenoAt());

        long template = insertFixture("""
                INSERT INTO sabloni_ugovora (naziv, verzija, sadrzaj_sablona, kreirao_korisnik_id)
                VALUES ('VES-24 ugovor', 1, 'Sadržaj testnog ugovora', ?)
                """, fixture.admin());
        LocalDate contractDate = LocalDate.now(ZoneOffset.UTC);
        Ugovor contract = new Ugovor(applicationId, preliminary.itemId(), template, "VES-24/01", "1234567890123456",
                "Testna banka", contractDate, new BigDecimal("150.00"), 10, fixture.admin());
        assertThrows(SQLException.class, () -> contracts.insert(connection, contract));
        contract.setRangStavkaId(publishRanking(fixture, 2, "KONACNA").itemId());
        long contractId = contracts.insert(connection, contract);
        Ugovor saved = contracts.findByApplicationId(connection, applicationId).orElseThrow();
        assertEquals(contractId, saved.getId());
        assertEquals(new BigDecimal("1500.00"), saved.getUkupniIznos());
        assertNotNull(saved.getKreiranAt());
        saved.setMjesecniIznos(new BigDecimal("160.00"));
        assertTrue(contracts.updateTerms(connection, saved));
        assertTrue(contracts.updateStatus(connection, contractId, StatusUgovora.NACRT, StatusUgovora.POTPISAN, contractDate, null));
        saved.setMjesecniIznos(new BigDecimal("170.00"));
        assertFalse(contracts.updateTerms(connection, saved));
        assertEquals(StatusUgovora.POTPISAN, contracts.findByNumber(connection, contract.getBrojUgovora()).orElseThrow().getStatus());
        assertEquals(contractDate, contracts.findById(connection, contractId).orElseThrow().getDatumPotpisivanja());
        assertEquals(new BigDecimal("1600.00"), contracts.findByCompetitionId(connection, fixture.competition().getId())
                .getFirst().getUkupniIznos());
    }


    @Test
    void draftWithCategoryMustBeEmptiedBeforeDeletion() throws SQLException {
        var draft = insertCompetition(insertUser("admin", Role.ADMIN), StatusKonkursa.NACRT);
        var category = insertCategory(draft.getId(), "Testna kategorija");
        var blocked = assertThrows(SQLException.class, () -> competitions.deleteDraft(connection, draft.getId()));
        assertEquals(1451, blocked.getErrorCode());
        assertTrue(categories.delete(connection, category.getId()));
        assertTrue(competitions.deleteDraft(connection, draft.getId()));
        assertFalse(competitions.deleteDraft(connection, draft.getId()));
        assertTrue(competitions.findById(connection, draft.getId()).isEmpty());
    }

    @Test
    void notificationIsUnreadUntilOpenedAndCannotBeReassignedRewrittenOrReopened() throws SQLException {
        var fixture = insertDraft();
        long id = insertFixture("""
                INSERT INTO notifikacije(korisnik_id,prijava_id,konkurs_id,naslov,poruka,tip)
                VALUES (?,?,?,'Rok za dopunu','Priložite obavezni dokument.','DOPUNA')
                """, fixture.studentUser(), fixture.application().getId(), fixture.competition().getId());
        var query = "SELECT * FROM notifikacije WHERE id=?";
        try (var ps = connection.prepareStatement(query)) {
            ps.setLong(1, id);
            try (var row = ps.executeQuery()) {
                assertTrue(row.next());
                assertFalse(row.getBoolean("procitano"));
                assertNull(row.getTimestamp("procitano_at"));
            }
            executeFixture("UPDATE notifikacije SET procitano=TRUE WHERE id=?", id);
            for (String change : List.of("procitano=FALSE", "poruka='Zamjena'",
                    "korisnik_id=" + fixture.reviewer(), "prijava_id=NULL")) {
                var error = assertThrows(SQLException.class,
                        () -> executeFixture("UPDATE notifikacije SET " + change + " WHERE id=?", id));
                assertEquals("45000", error.getSQLState());
            }
            try (var row = ps.executeQuery()) {
                assertTrue(row.next());
                assertEquals(fixture.studentUser(), row.getLong("korisnik_id"));
                assertEquals("Priložite obavezni dokument.", row.getString("poruka"));
                assertTrue(row.getBoolean("procitano"));
                assertNotNull(row.getTimestamp("procitano_at"));
            }
        }
    }

    @Test
    void dashboardGroupsByCompetitionFacultyAndCurrentStatusWithoutCountingOldStates() throws SQLException {
        var fixture = insertDraft();
        submit(fixture);
        long contest = fixture.competition().getId();
        long category = fixture.application().getKategorijaId();
        for (int i = 0; i < 3; i++) {
            long user = insertUser("dashboard" + i, Role.STUDENT);
            var student = new Student(user, LocalDate.of(2000, 3, 4), "Test", "Vitez", "Vitez");
            student.setJmbg("040300012003" + i);
            candidates.insert(connection, user, student);
            var app = new Application(candidates.findByUserId(connection, user).orElseThrow().getId(), contest, category);
            app.setId(applications.insert(connection, app));
            submit(new Fixture(fixture.competition(), app, fixture.admin(), fixture.reviewer(), user),
                    i == 2 ? "Drugi fakultet" : "Testni fakultet");
        }
        try (var statement = connection.prepareStatement("""
                SELECT status, broj_prijava FROM v_dashboard_prijave
                WHERE konkurs_id=? AND fakultet='Testni fakultet' ORDER BY status
                """)) {
            statement.setLong(1, contest);
            try (var rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("PODNESENA", rows.getString(1));
                assertEquals(3, rows.getLong(2));
                assertFalse(rows.next());
            }
            assertTrue(applications.updateStatus(connection, fixture.application().getId(),
                    StatusPrijave.PODNESENA, StatusPrijave.U_PROVJERI));
            try (var rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("PODNESENA", rows.getString(1));
                assertEquals(2, rows.getLong(2));
                assertTrue(rows.next());
                assertEquals("U_PROVJERI", rows.getString(1));
                assertEquals(1, rows.getLong(2));
                assertFalse(rows.next());
            }
        }
    }

    @Test
    void plannedInstallmentCanBeEditedAndDeletedButItsIdentityAndPaidStateAreProtected() throws SQLException {
        var payments = new PaymentDao();
        var installments = payments.findAll(connection).stream()
                .filter(row -> "DEMO-UG-2026-001".equals(row.contractNumber())).toList();
        assertEquals(3, installments.size());
        var paid = installments.getFirst();
        var planned = installments.get(1);
        var before = connection.setSavepoint();
        var date = planned.planned().plusDays(1);
        executeFixture("UPDATE isplate SET iznos=225.75, planirano_za=? WHERE id=?", date, planned.id());
        var changed = payments.findAll(connection).stream().filter(row -> row.id() == planned.id())
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("225.75"), changed.amount());
        assertEquals(date, changed.planned());
        var invalid = assertThrows(SQLException.class,
                () -> executeFixture("UPDATE isplate SET iznos=0 WHERE id=?", planned.id()));
        assertEquals(3819, invalid.getErrorCode());
        var renumber = assertThrows(SQLException.class,
                () -> executeFixture("UPDATE isplate SET broj_rate=4 WHERE id=?", planned.id()));
        assertEquals("45000", renumber.getSQLState());
        var reversal = assertThrows(SQLException.class, () -> executeFixture(
                "UPDATE isplate SET status='PLANIRANA', isplaceno_at=NULL WHERE id=?", paid.id()));
        assertEquals("45000", reversal.getSQLState());
        executeFixture("DELETE FROM isplate WHERE id=?", planned.id());
        assertEquals(2, payments.countForContract(connection, planned.contractId()));
        assertTrue(payments.findAll(connection).contains(paid));
        connection.rollback(before);
        assertTrue(payments.findAll(connection).containsAll(installments));
    }

    @Test
    void filtersApplicationsForVes48() throws SQLException {

        Fixture fixture = insertDraft();
        submit(fixture);

        long applicationId = fixture.application().getId();
        long competitionId = fixture.competition().getId();

        Application submitted = applications.findById(
                connection, applicationId
        ).orElseThrow();

        String protocol = submitted.getBrojProtokola();

        assertNotNull(protocol);
        assertEquals(StatusPrijave.PODNESENA, submitted.getStatus());

        // 2. Dohvat bez filtera.
        assertTrue(applications.findAll(connection).stream()
                .anyMatch(a -> a.getId() == applicationId));

        assertTrue(applications.findFiltered(
                connection, null, null, null
        ).stream().anyMatch(a -> a.getId() == applicationId));

        // 3. Filtriranje po konkursu.
        List<Application> byCompetition = applications.findFiltered(
                connection, competitionId, null, ""
        );

        assertTrue(byCompetition.stream()
                .anyMatch(a -> a.getId() == applicationId));

        assertTrue(byCompetition.stream()
                .allMatch(a -> a.getKonkursId() == competitionId));

        // 4. Filtriranje po statusu.
        List<Application> byStatus = applications.findFiltered(
                connection, null, StatusPrijave.PODNESENA, ""
        );

        assertTrue(byStatus.stream()
                .anyMatch(a -> a.getId() == applicationId));

        assertTrue(byStatus.stream()
                .allMatch(a -> a.getStatus() == StatusPrijave.PODNESENA));

        // 5. Sva tri filtera istovremeno.
        List<Application> combined = applications.findFiltered(
                connection,
                competitionId,
                StatusPrijave.PODNESENA,
                protocol
        );

        assertEquals(1, combined.stream()
                .filter(a -> a.getId() == applicationId)
                .count());

        assertTrue(combined.stream()
                .allMatch(a -> a.getKonkursId() == competitionId
                        && a.getStatus() == StatusPrijave.PODNESENA
                        && a.getBrojProtokola().contains(protocol)));

        // 6. Nepostojeći broj protokola.
        assertTrue(applications.findFiltered(
                connection,
                competitionId,
                StatusPrijave.PODNESENA,
                "NEPOSTOJECI_VES48_12345"
        ).isEmpty());

        // 7. Pogrešan status za ovu prijavu.
        assertTrue(applications.findFiltered(
                connection,
                competitionId,
                StatusPrijave.ODBIJENA,
                protocol
        ).isEmpty());

        // 8. Pokušaj SQL injection napada kroz pretragu.
        List<Application> injection = applications.findFiltered(
                connection,
                competitionId,
                null,
                "' OR 1=1 -- "
        );

        assertTrue(injection.isEmpty());

        Application afterTest = applications.findById(
                connection, applicationId
        ).orElseThrow();

        assertEquals(protocol, afterTest.getBrojProtokola());
        assertEquals(StatusPrijave.PODNESENA, afterTest.getStatus());
    }

    @Test
    void loadsApplicationDetailsForVes49() throws SQLException {

        // Kreiranje testne prijave
        Fixture fixture = insertDraft();
        submit(fixture);

        long applicationId = fixture.application().getId();

        // Dohvat osnovnih podataka prijave
        Application application = applications
                .findById(connection, applicationId)
                .orElseThrow();

        assertEquals(applicationId, application.getId());
        assertEquals(StatusPrijave.PODNESENA,
                application.getStatus());

        assertNotNull(application.getBrojProtokola());
        assertNotNull(application.getVrijemeZaprimanja());

        // Dohvat kandidata
        Student student = candidates
                .findById(connection, application.getStudentId())
                .orElseThrow();

        assertEquals(application.getStudentId(), student.getId());

        // Dohvat korisničkog računa kandidata
        var account = users
                .findById(connection, student.getKorisnikId())
                .orElseThrow();

        assertEquals(Role.STUDENT, account.role());
        assertEquals(student.getKorisnikId(),
                account.user().getId());

        // Dohvat konkursa
        Konkurs competition = competitions
                .findById(connection, application.getKonkursId())
                .orElseThrow();

        assertEquals(fixture.competition().getId(),
                competition.getId());

        // Dohvat članova domaćinstva
        var household = new HouseholdDao()
                .findByApplication(connection, applicationId);

        assertFalse(household.isEmpty());

        // Prijava bez priloženih dokumenata
        var applicationDocuments = documents
                .findByApplicationId(connection, applicationId);

        assertTrue(applicationDocuments.isEmpty());
    }


    @Test
    void disabledReviewerIsExcludedFromCommitteeCountAndDistribution() throws SQLException {
        Fixture fixture = insertDraft();
        long competitionId = fixture.competition().getId();
        var committee = new CommitteeDao();
        appointReviewer(competitionId, fixture.reviewer());
        assertEquals(1, committee.countActive(connection, competitionId));

        assertTrue(users.deactivate(connection, fixture.reviewer()));
        assertEquals(0, committee.countActive(connection, competitionId));
        assertTrue(committee.lockActiveReviewers(connection, competitionId).isEmpty());
    }

    @Test
    void createsDistributedAssignmentAndAuditOnRealMysql() throws SQLException {
        Fixture fixture = insertDraft();
        submit(fixture);
        fixture.competition().setStatus(StatusKonkursa.ZATVOREN);
        assertTrue(competitions.update(connection, fixture.competition(), StatusKonkursa.OTVOREN));
        long competitionId = fixture.competition().getId();
        appointReviewer(competitionId, fixture.reviewer());
        assertEquals(StatusKonkursa.ZATVOREN,
                competitions.findByIdForUpdate(connection, competitionId).orElseThrow().getStatus());
        assertEquals(List.of(fixture.reviewer()),
                new CommitteeDao().lockActiveReviewers(connection, competitionId).stream()
                        .map(CommitteeDao.ActiveReviewer::id).toList());
        assertEquals(List.of(fixture.application().getId()),
                assignments.lockApplications(connection, competitionId).stream()
                        .map(AssignmentDao.Candidate::id).toList());
        assertTrue(assignments.lockAssignments(connection, competitionId).isEmpty());
        var beforeOverview = assignments.distributionGroups(connection, competitionId);
        assertEquals(1, beforeOverview.size());
        assertEquals(1L, beforeOverview.getFirst().pending());
        assertEquals(0L, beforeOverview.getFirst().assigned());
        var batch = List.of(new Assignment(fixture.application().getId(), fixture.reviewer(), fixture.admin()));
        Savepoint beforeDistribution = connection.setSavepoint();
        assignments.insertDistributed(connection, batch);
        audit.logDistributedAssignments(connection, batch);
        var assignment = assignments.findByApplicationId(connection, fixture.application().getId()).orElseThrow();
        assertEquals(StatusDodjele.DODIJELJENA, assignment.getStatus());
        assertEquals(fixture.reviewer(), assignment.getKomisijaKorisnikId());
        assertEquals(1, assignments.lockAssignments(connection, competitionId).size());
        var afterOverview = assignments.distributionGroups(connection, competitionId);
        assertEquals(1, afterOverview.size());
        assertEquals(fixture.reviewer(), afterOverview.getFirst().reviewerId());
        assertEquals(1L, afterOverview.getFirst().assigned());
        assertEquals(0L, afterOverview.getFirst().pending());
        assertTrue(audit.findByEntity(connection, "dodjele_prijava", assignment.getId()).stream()
                .anyMatch(event -> event.getAkcija() == AkcijaAuditLog.INSERT
                        && fixture.admin() == event.getKorisnikId()));
        assertThrows(SQLException.class, () -> assignments.insertDistributed(connection, batch));
        connection.rollback(beforeDistribution);
        assertTrue(assignments.findByApplicationId(connection, fixture.application().getId()).isEmpty());
        assertTrue(audit.findByEntity(connection, "dodjele_prijava", assignment.getId()).isEmpty());
    }

    private long insertUser(String username, Role role) throws SQLException {
        String uniqueUsername = "ves24.fixture." + username;
        return users.insert(connection, "Test", "VES-24", uniqueUsername, uniqueUsername + "@example.invalid", "x".repeat(60), role);
    }

    private Student insertCandidate(long userId) throws SQLException {
        Student student = new Student(userId, LocalDate.of(2000, 3, 4), "Testna ulica", "Vitez", "Vitez");
        student.setJmbg("0403000120024");
        candidates.insert(connection, userId, student);
        return candidates.findByUserId(connection, userId).orElseThrow();
    }

    private Konkurs insertCompetition(long admin, StatusKonkursa status) throws SQLException {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        Konkurs competition = new Konkurs("Konkurs D'Amico", "2026/2027", null, new BigDecimal("10000.00"),
                10, now.minusDays(1), now.plusDays(1), now.plusDays(2), now.plusDays(3), status, admin);
        competition.setId(competitions.insert(connection, competition));
        return competition;
    }

    private Kategorija insertCategory(long competition, String name) throws SQLException {
        Kategorija category = new Kategorija(competition, name, null, 5L, null, true);
        category.setId(categories.insert(connection, category));
        return category;
    }

    private long insertCriterion(long competition, Long category, String name) throws SQLException {
        return criteria.insert(connection, new Kriterij(competition, category, name, null, TipKriterija.FORMULA,
                "PROSJEK_OCJENA", BigDecimal.ONE, null, new BigDecimal("20.00"), true));
    }

    private Fixture insertDraft() throws SQLException {
        long admin = insertUser("admin", Role.ADMIN);
        long reviewer = insertUser("reviewer", Role.KOMISIJA);
        long studentUser = insertUser("student", Role.STUDENT);
        Konkurs competition = insertCompetition(admin, StatusKonkursa.OTVOREN);
        Kategorija category = insertCategory(competition.getId(), "Redovni studenti");
        Application application = new Application(insertCandidate(studentUser).getId(), competition.getId(), category.getId());
        application.setId(applications.insert(connection, application));
        return new Fixture(competition, application, admin, reviewer, studentUser);
    }

    private void submit(Fixture fixture) throws SQLException {
        submit(fixture, "Testni fakultet");
    }

    private void submit(Fixture fixture, String faculty) throws SQLException {
        Application application = fixture.application();
        application.setCiklusStudijaSnapshot(CiklusStudija.I);
        application.setGodinaStudijaSnapshot(2);
        application.setFakultetSnapshot(faculty);
        application.setProsjekOcjenaSnapshot(new BigDecimal("8.75"));
        assertTrue(applications.updateDetails(connection, application));
        executeFixture("""
                INSERT INTO clanovi_domacinstva (prijava_id, ime_prezime, srodstvo, godina_rodjenja, status_clana, je_podnosilac)
                VALUES (?, 'Test VES-24', 'STUDENT', 2000, 'STUDENT_UCENIK', TRUE)
                """, application.getId());
        assertTrue(applications.updateStatus(connection, application.getId(), StatusPrijave.DRAFT, StatusPrijave.PODNESENA));
    }

    private long assign(Fixture fixture) throws SQLException {
        fixture.competition().setStatus(StatusKonkursa.ZATVOREN);
        assertTrue(competitions.update(connection, fixture.competition(), StatusKonkursa.OTVOREN));
        appointReviewer(fixture.competition().getId(), fixture.reviewer());
        return assignments.insert(connection, new Assignment(fixture.application().getId(), fixture.reviewer(), fixture.admin()));
    }

    private void appointReviewer(long competition, long reviewer) throws SQLException {
        executeFixture("INSERT INTO clanovi_komisije_konkursa (konkurs_id, korisnik_id) VALUES (?, ?)", competition, reviewer);
    }

    private long insertPdf(long uploader, String key) throws SQLException {
        return documents.insertPdf(connection, "Dokument D'Amico.pdf", key + ".pdf", "ves24/" + key + ".pdf", 1000,
                "application/pdf", "a".repeat(64), uploader);
    }

    private Ranking publishRanking(Fixture fixture, int version, String type) throws SQLException {
        var ranking = insertRanking(fixture, version, type);
        var rankings = new RankingDao();
        assertTrue(rankings.confirm(connection, ranking.id(), fixture.admin()));
        assertTrue(rankings.publish(connection, ranking.id(), fixture.admin()));
        return ranking;
    }

    private Ranking insertRanking(Fixture fixture, int version, String type) throws SQLException {
        long rankingId = insertFixture("""
                INSERT INTO rang_liste (kategorija_id, verzija_broj, tip_liste, kreirao_korisnik_id) VALUES (?, ?, ?, ?)
                """, fixture.application().getKategorijaId(), version, type, fixture.admin());
        long itemId = insertFixture("""
                INSERT INTO rang_lista_stavke (rang_lista_id, prijava_id, pozicija, ukupno_bodova, ime_studenta_snapshot,
                    prezime_studenta_snapshot, vrijeme_zaprimanja_snapshot, status_stipendije)
                SELECT ?, id, 1, 9.00, 'Test', 'VES-24', vrijeme_zaprimanja, 'OSTVARIO' FROM prijave WHERE id = ?
                """, rankingId, fixture.application().getId());
        return new Ranking(rankingId, itemId);
    }

    private long insertFixture(String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindFixture(statement, values);
            assertEquals(1, statement.executeUpdate());
            try (ResultSet keys = statement.getGeneratedKeys()) {
                assertTrue(keys.next());
                return keys.getLong(1);
            }
        }
    }

    private void executeFixture(String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindFixture(statement, values);
            assertEquals(1, statement.executeUpdate());
        }
    }

    private void bindFixture(PreparedStatement statement, Object[] values) throws SQLException {
        for (int index = 0; index < values.length; index++) {
            statement.setObject(index + 1, values[index]);
        }
    }

    private record Fixture(Konkurs competition, Application application, long admin, long reviewer, long studentUser) {
    }

    private record Ranking(long id, long itemId) {
    }
}
