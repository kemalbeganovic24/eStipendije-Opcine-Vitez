package org.example.service;

import org.example.dao.*;
import org.example.model.KomisijaClan;
import org.example.model.OdnosiSeNa;
import org.example.model.PredlozakKategorije;
import org.example.model.StatusKonkursa;
import org.example.model.TipKriterija;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.example.model.StatusKonkursa.*;
import static org.junit.jupiter.api.Assertions.*;

class KonkursOpeningTest {
    private static final KonkursInputs.Category CATEGORY = new KonkursInputs.Category("Uspjeh", "", "5", "", true);
    private static final KonkursInputs.Criterion SCALE = new KonkursInputs.Criterion(
            null, "Prosjek", "", TipKriterija.SKALA, "PROSJEK_OCJENA", "", "", "20", true);
    private static final KonkursInputs.Requirement DOCUMENT = new KonkursInputs.Requirement(
            null, 1, true, "", "", null, "", OdnosiSeNa.STUDENT, "", true);

    private Connection keeper;
    private KonkursService service;
    private long competition;
    private long category;
    private long criterion;
    private long band;
    private long document;

    @BeforeEach
    void readyDraft() throws SQLException, IOException {
        String url = "jdbc:h2:mem:ves156_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        try (var sql = new InputStreamReader(KonkursOpeningTest.class.getResourceAsStream("competition-opening.sql"),
                StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        service = new KonkursService(new CompetitionDao(), new CategoryDao(), new CriterionDao(), new ScaleDao(),
                new DocumentDao(), new CommitteeDao(), new ReferenceDao(), new UserDao(), new AuditDao(),
                () -> DriverManager.getConnection(url));
        login(1);
        competition = service.createCompetition(input("Stipendije"));
        category = service.addCategory(competition, CATEGORY);
        criterion = service.addCriterion(competition, SCALE);
        band = service.addScaleBand(criterion, "6", "10", "20");
        document = service.addRequirement(competition, DOCUMENT);
        service.appointCommitteeMember(competition, 2);
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @Test
    void deletingEmptyDraftRecordsActorOnceAndPreservesOtherCompetitions() throws SQLException {
        long empty = service.createCompetition(input("Za brisanje"));
        service.deleteCompetition(empty);
        assertTrue(new CompetitionDao().findById(keeper, empty).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.deleteCompetition(empty));
        assertEquals(NACRT, service.getCompetition(competition).getStatus());
        try (var statement = keeper.createStatement();
             var rows = statement.executeQuery("SELECT korisnik_id, entitet_id FROM audit_log "
                     + "WHERE akcija='DELETE' AND entitet='konkursi'")) {
            assertTrue(rows.next());
            assertEquals(1L, rows.getLong(1));
            assertEquals(empty, rows.getLong(2));
            assertFalse(rows.next());
        }
    }

    @Test
    void auditFailureRestoresDeletedDraft() throws SQLException {
        long empty = service.createCompetition(input("Povrat nacrta"));
        try (var statement = keeper.createStatement()) {
            statement.execute("ALTER TABLE audit_log ADD CHECK (akcija <> 'DELETE')");
        }
        int before = auditCount();
        assertThrows(SQLException.class, () -> service.deleteCompetition(empty));
        assertEquals(NACRT, service.getCompetition(empty).getStatus());
        assertEquals(before, auditCount());
    }

    @Test
    void opensCompleteDraftAtQuotaLimitAndRecordsAdministrator() throws SQLException {
        service.addCategory(competition, new KonkursInputs.Category("Neaktivna", "", "10", "", false));
        assertTrue(service.checkReadyToOpen(competition).isEmpty());
        service.changeStatus(competition, OTVOREN);
        var opened = service.getCompetition(competition);
        assertEquals(OTVOREN, opened.getStatus());
        assertEquals(1L, opened.getIzmijenioKorisnikId());
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(competition, OTVOREN));
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(competition, NACRT));
        assertEquals(OTVOREN, service.getCompetition(competition).getStatus());
    }

    @Test
    void emptyDraftCannotUseConfigurationFromAnotherCompetition() throws SQLException {
        long empty = service.createCompetition(input("Drugi konkurs"));
        var problems = service.checkReadyToOpen(empty);
        assertEquals(4, problems.size());
        var error = assertThrows(IllegalArgumentException.class, () -> service.changeStatus(empty, OTVOREN));
        for (String problem : problems) assertTrue(error.getMessage().contains(problem));
        assertEquals(NACRT, service.getCompetition(empty).getStatus());
        assertTrue(service.checkReadyToOpen(competition).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "UPDATE kategorije_stipendija SET aktivna = FALSE, aktivnu kategoriju",
            "UPDATE kriteriji_bodovanja SET aktivan = FALSE, aktivan kriterij",
            "UPDATE zahtjevi_dokumenata SET aktivan = FALSE, zahtijevani dokument",
            "UPDATE clanovi_komisije_konkursa SET aktivan = FALSE, člana komisije",
            "UPDATE korisnici SET aktivan = FALSE WHERE id = 2, člana komisije",
            "UPDATE kategorije_stipendija SET kvota_stipendija = 6, Zbir kvota",
            "UPDATE konkursi SET datum_do = TIMESTAMP '2000-01-01 00:00:00', Rok konkursa"
    })
    void openingRechecksConditionsAfterSuccessfulPreview(String change, String expected) throws SQLException {
        assertTrue(service.checkReadyToOpen(competition).isEmpty());
        try (var s = keeper.createStatement()) {
            assertEquals(1, s.executeUpdate(change));
        }
        assertOpeningBlocked(expected);
    }

    @Test
    void eachActiveScaleNeedsItsOwnInterval() throws SQLException {
        var extra = new KonkursInputs.Criterion(null, "Druga skala", "", TipKriterija.SKALA,
                "PROSJEK_OCJENA", "", "", "10", true);
        long second = service.addCriterion(competition, extra);
        assertOpeningBlocked("nema nijedan interval");
        service.addScaleBand(second, "6", "10", "10");
        service.changeStatus(competition, OTVOREN);
        assertEquals(OTVOREN, service.getCompetition(competition).getStatus());
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 4, 5, 999})
    void onlyActiveCommitteeAccountsCanBeAppointed(long userId) throws SQLException {
        assertEquals(List.of(2L, 3L), service.listAppointableUsers().stream().map(a -> a.user().getId()).sorted().toList());
        int before = auditCount();
        assertThrows(IllegalArgumentException.class, () -> service.appointCommitteeMember(competition, userId));
        assertEquals(List.of(2L), activeMembers());
        assertEquals(before, auditCount());
    }

    @Test
    void draftAllowsRemovingLastMemberButCannotOpenUntilReplaced() throws SQLException {
        service.removeCommitteeMember(competition, 2);
        assertTrue(service.listCommittee(competition).isEmpty());
        assertOpeningBlocked("člana komisije");
        service.appointCommitteeMember(competition, 3);
        service.changeStatus(competition, OTVOREN);
        assertEquals(List.of(3L), activeMembers());
    }

    @ParameterizedTest
    @EnumSource(value = StatusKonkursa.class, names = {"OTVOREN", "ZATVOREN"})
    void committeeCanChangeButCannotLoseLastActiveMember(StatusKonkursa status) throws SQLException {
        service.changeStatus(competition, OTVOREN);
        if (status == ZATVOREN) service.changeStatus(competition, ZATVOREN);
        service.appointCommitteeMember(competition, 3);
        service.removeCommitteeMember(competition, 2);
        assertEquals(List.of(3L), activeMembers());
        assertEquals(2, service.listCommittee(competition).size());
        int before = auditCount();
        assertThrows(IllegalArgumentException.class, () -> service.removeCommitteeMember(competition, 3));
        assertEquals(before, auditCount());
        assertEquals(List.of(3L), activeMembers());
        service.appointCommitteeMember(competition, 2);
        assertEquals(List.of(2L, 3L), activeMembers());
    }

    @Test
    void disabledAccountCannotSubstituteForLastActiveMember() throws SQLException {
        service.changeStatus(competition, OTVOREN);
        service.appointCommitteeMember(competition, 3);
        assertTrue(new UserDao().deactivate(keeper, 3));
        assertThrows(IllegalArgumentException.class, () -> service.removeCommitteeMember(competition, 2));
        service.removeCommitteeMember(competition, 3);
        assertEquals(List.of(2L), activeMembers());
    }

    @ParameterizedTest
    @EnumSource(value = StatusKonkursa.class, names = {"OBJAVLJEN", "ARHIVIRAN"})
    void publishedAndArchivedCompetitionsRejectCommitteeChanges(StatusKonkursa status) throws SQLException {
        setStatus(status);
        int before = auditCount();
        var removal = assertThrows(IllegalArgumentException.class, () -> service.removeCommitteeMember(competition, 2));
        assertTrue(removal.getMessage().contains("Komisija se više ne može mijenjati"));
        assertThrows(IllegalArgumentException.class, () -> service.appointCommitteeMember(competition, 3));
        assertEquals(List.of(2L), activeMembers());
        assertEquals(before, auditCount());
    }

    @ParameterizedTest
    @EnumSource(value = StatusKonkursa.class, mode = EnumSource.Mode.EXCLUDE, names = "NACRT")
    void configurationIsLockedOutsideDraft(StatusKonkursa status) throws SQLException {
        setStatus(status);
        int before = auditCount();
        assertLocked(() -> service.updateCompetition(competition, input("Izmijenjen konkurs")));
        assertLocked(() -> service.deleteCompetition(competition));
        assertLocked(() -> service.addCategory(competition, CATEGORY));
        assertLocked(() -> service.updateCategory(category, CATEGORY));
        assertLocked(() -> service.deleteCategory(category));
        assertLocked(() -> service.addCriterion(competition, SCALE));
        assertLocked(() -> service.updateCriterion(criterion, SCALE));
        assertLocked(() -> service.deleteCriterion(criterion));
        assertLocked(() -> service.addScaleBand(criterion, "1", "5", "5"));
        assertLocked(() -> service.deleteScaleBand(criterion, band));
        assertLocked(() -> service.applyDocumentTemplate(competition, category, PredlozakKategorije.A));
        assertLocked(() -> service.addRequirement(competition, DOCUMENT));
        assertLocked(() -> service.updateRequirement(document, DOCUMENT));
        assertLocked(() -> service.deleteRequirement(document));
        assertEquals(status, service.getCompetition(competition).getStatus());
        assertEquals(before, auditCount());
    }

    @ParameterizedTest
    @ValueSource(longs = {2, 5})
    void nonAdminsCannotOpenOrConfigureCompetition(long userId) throws SQLException {
        login(userId);
        int before = auditCount();
        assertThrows(SecurityException.class, () -> service.checkReadyToOpen(competition));
        assertThrows(SecurityException.class, () -> service.deleteCompetition(competition));
        assertThrows(SecurityException.class, () -> service.changeStatus(competition, OTVOREN));
        assertThrows(SecurityException.class, () -> service.appointCommitteeMember(competition, 3));
        assertThrows(SecurityException.class, () -> service.removeCommitteeMember(competition, 2));
        assertThrows(SecurityException.class, () -> service.deleteCategory(category));
        assertEquals(before, auditCount());
    }

    private void assertOpeningBlocked(String expected) throws SQLException {
        var problems = service.checkReadyToOpen(competition);
        assertEquals(1, problems.size());
        assertTrue(problems.getFirst().contains(expected), problems::toString);
        int before = auditCount();
        var error = assertThrows(IllegalArgumentException.class, () -> service.changeStatus(competition, OTVOREN));
        assertTrue(error.getMessage().contains(problems.getFirst()));
        assertEquals(NACRT, service.getCompetition(competition).getStatus());
        assertEquals(before, auditCount());
    }

    private static void assertLocked(Executable operation) {
        var error = assertThrows(IllegalArgumentException.class, operation);
        assertTrue(error.getMessage().contains("nije nacrt"), error::getMessage);
    }

    private void login(long id) throws SQLException {
        Session.setCurrentUser(new UserDao().findById(keeper, id).orElseThrow());
    }

    private static KonkursInputs.Competition input(String name) {
        var today = LocalDate.now(DateTimes.LOCAL_ZONE);
        return new KonkursInputs.Competition(name, "2026/2027", "", "5000", "5", today.minusDays(1),
                today.plusDays(10), null, null);
    }

    private void setStatus(StatusKonkursa status) throws SQLException {
        try (var ps = keeper.prepareStatement("UPDATE konkursi SET status = ? WHERE id = ?")) {
            ps.setString(1, status.name());
            ps.setLong(2, competition);
            assertEquals(1, ps.executeUpdate());
        }
    }

    private List<Long> activeMembers() throws SQLException {
        return service.listCommittee(competition).stream().filter(KomisijaClan::aktivan)
                .map(KomisijaClan::korisnikId).sorted().toList();
    }

    private int auditCount() throws SQLException {
        try (var s = keeper.createStatement(); var rows = s.executeQuery("SELECT COUNT(*) FROM audit_log")) {
            assertTrue(rows.next());
            return rows.getInt(1);
        }
    }
}
