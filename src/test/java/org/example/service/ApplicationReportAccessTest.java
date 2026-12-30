package org.example.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.dao.UserDao;
import org.example.model.SessionUser;
import org.example.util.DatabaseConnection;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class ApplicationReportAccessTest {
    private final ApplicationDetailsService service = new ApplicationDetailsService();
    private Connection keeper;
    private MockedStatic<DatabaseConnection> database;

    @BeforeEach
    void setup() throws SQLException, IOException {
        String url = "jdbc:h2:mem:ves154_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        try (var sql = new InputStreamReader(ApplicationReportAccessTest.class
                .getResourceAsStream("application-report-access.sql"), StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        // Zamjenjujemo samo izvor konekcije. Provjere računa i dodjele koriste stvarne DAO upite.
        database = mockStatic(DatabaseConnection.class);
        database.when(DatabaseConnection::getConnection).thenAnswer(call -> DriverManager.getConnection(url));
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (database != null) database.close();
        if (keeper != null) keeper.close();
    }

    @Test
    void activeAdminReadsDetailsAndPdfWithoutAssignmentButCannotReviewDocuments() throws Exception {
        var admin = login(1);
        update("DELETE FROM dodjele_prijava WHERE prijava_id = 101");
        var details = service.getDetails(admin, 101);
        assertEquals(101L, details.application().getId());
        assertEquals("Ana Anić", details.candidateAccount().fullName());
        assertFalse(details.canReviewDocuments());
        assertThrows(SecurityException.class, () -> service.getAssignedDetails(admin, 101));
        assertOnlyAnasReport(admin);
    }

    @ParameterizedTest
    @CsvSource({"DODIJELJENA, true", "U_OBRADI, true", "ZAVRSENA, false"})
    void assignedReviewerCanReadButOnlyOpenAssignmentsAllowDecisions(String status, boolean canReview)
            throws Exception {
        var reviewer = login(2);
        try (var ps = keeper.prepareStatement("UPDATE dodjele_prijava SET status = ? WHERE prijava_id = 101")) {
            ps.setString(1, status);
            assertEquals(1, ps.executeUpdate());
        }
        var details = service.getAssignedDetails(reviewer, 101);
        assertEquals(101L, details.application().getId());
        assertEquals(canReview, details.canReviewDocuments());
        assertEquals(1, details.documents().size());
        assertEquals("ana-studij.pdf", details.documents().getFirst().name());
        assertThrows(SecurityException.class, () -> service.getDetails(reviewer, 101));
        assertOnlyAnasReport(reviewer);
    }

    @Test
    void membershipAloneDoesNotGrantAccessToAnotherReviewersOrUnassignedApplication() throws SQLException {
        var reviewer = login(2);
        service.checkReportAccess(reviewer, 101);
        assertDenied(reviewer, 102);
        update("DELETE FROM dodjele_prijava WHERE prijava_id = 102");
        assertDenied(reviewer, 102);
    }

    @Test
    void studentCannotUseStaffEndpointsForOwnOrAnotherStudentsApplication() throws SQLException {
        var student = login(4);
        assertDenied(student, 101);
        assertDenied(student, 102);
        database.verifyNoInteractions();
    }

    @Test
    void reassignmentRevokesOpenReportAndGrantsAccessToNewReviewer() throws Exception {
        var previous = login(2);
        assertOnlyAnasReport(previous);
        update("UPDATE dodjele_prijava SET komisija_korisnik_id = 3 WHERE prijava_id = 101");

        assertTrue(Session.isCurrent(previous));
        assertDenied(previous, 101);
        var replacement = login(3);
        assertEquals(101L, service.getAssignedDetails(replacement, 101).application().getId());
        assertOnlyAnasReport(replacement);
    }

    @Test
    void cancelledAssignmentInvalidatesReportEvenWithActiveMembership() throws SQLException {
        var reviewer = login(2);
        service.report(reviewer, 101);
        update("UPDATE dodjele_prijava SET status = 'OTKAZANA' WHERE prijava_id = 101");
        assertDenied(reviewer, 101);
    }

    @Test
    void membershipInAnotherCompetitionCannotReplaceRevokedMembership() throws SQLException {
        var reviewer = login(2);
        service.report(reviewer, 101);
        update("UPDATE clanovi_komisije_konkursa SET aktivan = FALSE WHERE konkurs_id = 20 AND korisnik_id = 2");
        assertDenied(reviewer, 101);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2})
    void deactivatedAccountLosesAccessDuringCurrentSession(long userId) throws SQLException {
        var actor = login(userId);
        service.report(actor, 101);
        assertTrue(new UserDao().deactivate(keeper, userId));
        assertTrue(Session.isCurrent(actor));
        assertDenied(actor, 101);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2})
    void changedDatabaseRoleInvalidatesPreviouslyAuthorizedAccess(long userId) throws SQLException {
        var actor = login(userId);
        service.checkReportAccess(actor, 101);
        try (var ps = keeper.prepareStatement("UPDATE korisnici SET uloga_id = 3 WHERE id = ?")) {
            ps.setLong(1, userId);
            assertEquals(1, ps.executeUpdate());
        }
        assertDenied(actor, 101);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2})
    void expiredSessionCannotReuseReportAccessAfterSameUserLogsInAgain(long userId) throws SQLException {
        var expired = login(userId);
        service.report(expired, 101);
        service.checkReportAccess(expired, 101);
        database.clearInvocations();

        Session.clear();
        assertDenied(expired, 101);
        var current = login(userId);
        assertNotSame(expired, current);
        assertDenied(expired, 101);
        database.verifyNoInteractions();
        service.checkReportAccess(current, 101);
    }

    private void assertOnlyAnasReport(SessionUser actor) throws SQLException, IOException {
        var report = service.report(actor, 101);
        assertEquals(101L, report.details().application().getId());
        assertEquals(List.of("ana-studij.pdf"), report.files().stream().map(file -> file.name()).toList());
        try (var pdf = Loader.loadPDF(ApplicationReportPdf.render(report))) {
            service.checkReportAccess(actor, 101);
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("STIP-101"));
            assertTrue(text.contains("Ana Anić"));
            assertTrue(text.contains("ana-studij.pdf"));
            assertFalse(text.contains("STIP-102"));
            assertFalse(text.contains("Dino Delić"));
            assertFalse(text.contains("dino-studij.pdf"));
        }
    }

    private void assertDenied(SessionUser actor, long applicationId) {
        assertThrows(SecurityException.class, () -> service.checkReportAccess(actor, applicationId));
        assertThrows(SecurityException.class, () -> service.report(actor, applicationId));
        assertThrows(SecurityException.class, () -> service.getDetails(actor, applicationId));
        assertThrows(SecurityException.class, () -> service.getAssignedDetails(actor, applicationId));
    }

    private SessionUser login(long userId) throws SQLException {
        Session.setCurrentUser(new UserDao().findById(keeper, userId).orElseThrow());
        return Session.getCurrentUser();
    }

    private void update(String sql) throws SQLException {
        try (var statement = keeper.createStatement()) {
            assertEquals(1, statement.executeUpdate(sql));
        }
    }
}
