package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.DocumentDao;
import org.example.dao.SupplementRequestDao;
import org.example.model.AuthUser;
import org.example.model.ApplicationDocument;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusDokumenta;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.model.User;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SupplementRequestServiceTest {
    @AfterEach
    void logout() {
        Session.clear();
    }

    static SessionUser login(long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setKorisnickoIme("test" + id);
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }

    @Test
    void reasonAndDeadlineAreValidated() {
        assertEquals("Nova ovjera", SupplementRequestService.normalizeReason("  Nova ovjera  "));
        assertThrows(IllegalArgumentException.class, () -> SupplementRequestService.normalizeReason(" "));
        assertThrows(IllegalArgumentException.class, () -> SupplementRequestService.normalizeReason(null));
        assertThrows(IllegalArgumentException.class,
                () -> SupplementRequestService.normalizeReason("x".repeat(2001)));
        var now = LocalDateTime.of(2026, 12, 28, 12, 0);
        assertTrue(SupplementRequestService.canRequest(StatusPrijave.PODNESENA, StatusKonkursa.ZATVOREN, now, now));
        assertFalse(SupplementRequestService.canRequest(StatusPrijave.U_PROVJERI, StatusKonkursa.OTVOREN, now, now));
        assertFalse(SupplementRequestService.canRequest(StatusPrijave.PODNESENA, StatusKonkursa.ZATVOREN, null, now));
        assertFalse(SupplementRequestService.canRequest(StatusPrijave.PODNESENA, StatusKonkursa.ZATVOREN, now.minusSeconds(1), now));
        assertFalse(SupplementRequestService.canRequest(StatusPrijave.DRAFT, StatusKonkursa.OTVOREN, now, now));
        assertFalse(SupplementRequestService.canRequest(StatusPrijave.BODOVANA, StatusKonkursa.ZATVOREN, now, now));
        assertFalse(SupplementRequestService.canRequest(StatusPrijave.PODNESENA, StatusKonkursa.OBJAVLJEN, now, now));
    }

    @Test
    void preservesExistingStudentReplacementRightsButPreventsCommitteeWritesOutsideClosedCompetition() throws Exception {
        var now = DateTimes.nowUtc();
        assertTrue(SupplementRequestService.canReplace(StatusKonkursa.OTVOREN, now, now));
        assertTrue(SupplementRequestService.canReplace(StatusKonkursa.ZATVOREN, now, now));
        assertFalse(SupplementRequestService.canReplace(StatusKonkursa.ZATVOREN, now.minusSeconds(1), now));
        assertFalse(SupplementRequestService.canReplace(StatusKonkursa.OBJAVLJEN, now, now));

        var actor = login(2, Role.KOMISIJA);
        Connection c = mock(Connection.class);
        try (var access = mockStatic(ApplicationReviewAccess.class);
             var contexts = mockConstruction(SupplementRequestDao.class);
             var docs = mockConstruction(DocumentDao.class);
             var audits = mockConstruction(AuditDao.class)) {
            var service = new SupplementRequestService(() -> c);
            var dao = contexts.constructed().getFirst();
            for (StatusKonkursa status : StatusKonkursa.values()) {
                if (status == StatusKonkursa.ZATVOREN) continue;
                when(dao.lockContext(c, 10, 2)).thenReturn(Optional.of(new SupplementRequestDao.Context(
                        StatusPrijave.U_PROVJERI, status, now.plusDays(1), now)));
                assertThrows(IllegalArgumentException.class, () -> service.request(actor, 10, 100, "Razlog"));
            }
            verifyNoInteractions(docs.constructed().getFirst(), audits.constructed().getFirst());
            verify(c, times(StatusKonkursa.values().length - 1)).rollback();
            verify(c, never()).commit();
        }
    }

    @Test
    void rejectsAdminStudentExpiredSessionAndInvalidIdsWithoutConnection() {
        var service = new SupplementRequestService(() -> { throw new AssertionError("Unexpected connection"); });
        var admin = login(1, Role.ADMIN);
        assertThrows(SecurityException.class, () -> service.request(admin, 10, 100, "Razlog"));
        var student = login(3, Role.STUDENT);
        assertThrows(SecurityException.class, () -> service.request(student, 10, 100, "Razlog"));
        var reviewer = login(2, Role.KOMISIJA);
        assertThrows(IllegalArgumentException.class, () -> service.request(reviewer, 10, -100, "Razlog"));
        assertThrows(IllegalArgumentException.class, () -> service.request(reviewer, 10, 100, " "));
        Session.clear();
        assertThrows(SecurityException.class, () -> service.request(reviewer, 10, 100, "Razlog"));
    }

    @Test
    void requestsWithCorrectScopeAndAuditsOnlyFirstStatusChange() throws Exception {
        var actor = login(2, Role.KOMISIJA);
        Connection c = mock(Connection.class);
        try (var access = mockStatic(ApplicationReviewAccess.class);
             var contexts = mockConstruction(SupplementRequestDao.class, (dao, ctx) -> {
                 when(dao.lockContext(c, 10, 2)).thenReturn(Optional.of(context(StatusPrijave.PODNESENA)));
                 when(dao.currentStatus(c, 10)).thenReturn(Optional.of(StatusPrijave.DOPUNA_TRAZENA));
             });
             var docs = mockConstruction(DocumentDao.class, (dao, ctx) -> {
                 when(dao.lockPendingLatestForReview(c, 10, 100)).thenReturn(true);
                 when(dao.findById(c, 100)).thenReturn(Optional.of(new ApplicationDocument()));
                 when(dao.review(c, 100, StatusDokumenta.DOPUNA_TRAZENA, "Nova ovjera", 2)).thenReturn(true);
             });
             var audits = mockConstruction(AuditDao.class)) {
            var service = new SupplementRequestService(() -> c);
            service.request(actor, 10, 100, "  Nova ovjera  ");
            access.verify(() -> ApplicationReviewAccess.requireActive(c, actor));
            verify(docs.constructed().getFirst()).review(c, 100, StatusDokumenta.DOPUNA_TRAZENA, "Nova ovjera", 2);
            verify(audits.constructed().getFirst()).log(eq(c), eq(2L), eq("STATUS_CHANGE"), eq("prijave"),
                    eq(10L), contains("DOPUNA_TRAZENA"));
            verify(c).commit();

            when(contexts.constructed().getFirst().lockContext(c, 10, 2))
                    .thenReturn(Optional.of(context(StatusPrijave.DOPUNA_TRAZENA)));
            service.request(actor, 10, 100, "Nova ovjera");
            verify(audits.constructed().getFirst(), times(1)).log(eq(c), eq(2L), eq("STATUS_CHANGE"), eq("prijave"),
                    eq(10L), anyString());
            verify(c, times(2)).commit();
        }
    }

    @Test
    void rejectsUnavailableAssignmentInactiveAccountExpiredDeadlineAndOldVersion() throws Exception {
        var actor = login(2, Role.KOMISIJA);
        Connection c = mock(Connection.class);
        try (var access = mockStatic(ApplicationReviewAccess.class);
             var contexts = mockConstruction(SupplementRequestDao.class);
             var docs = mockConstruction(DocumentDao.class);
             var audits = mockConstruction(AuditDao.class)) {
            var service = new SupplementRequestService(() -> c);
            var dao = contexts.constructed().getFirst();
            access.when(() -> ApplicationReviewAccess.requireActive(c, actor)).thenThrow(new SecurityException());
            assertThrows(SecurityException.class, () -> service.request(actor, 10, 100, "Razlog"));
            access.reset();
            when(dao.lockContext(c, 10, 2)).thenReturn(Optional.empty());
            assertThrows(SecurityException.class, () -> service.request(actor, 10, 100, "Razlog"));
            when(dao.lockContext(c, 10, 2)).thenReturn(Optional.of(new SupplementRequestDao.Context(
                    StatusPrijave.U_PROVJERI, StatusKonkursa.ZATVOREN, DateTimes.nowUtc().minusDays(1), DateTimes.nowUtc())));
            assertThrows(IllegalArgumentException.class, () -> service.request(actor, 10, 100, "Razlog"));
            when(dao.lockContext(c, 10, 2)).thenReturn(Optional.of(context(StatusPrijave.U_PROVJERI)));
            assertThrows(IllegalArgumentException.class, () -> service.request(actor, 10, 100, "Razlog"));
            verify(docs.constructed().getFirst(), never()).review(any(), anyLong(), any(), any(), anyLong());
            verify(c, times(4)).rollback();
            verify(c, never()).commit();
            verifyNoInteractions(audits.constructed().getFirst());
        }
    }

    @Test
    void rollsBackIfDatabaseTriggerDoesNotSetApplicationStatus() throws Exception {
        var actor = login(2, Role.KOMISIJA);
        Connection c = mock(Connection.class);
        try (var access = mockStatic(ApplicationReviewAccess.class);
             var contexts = mockConstruction(SupplementRequestDao.class, (dao, ctx) -> {
                 when(dao.lockContext(c, 10, 2)).thenReturn(Optional.of(context(StatusPrijave.PODNESENA)));
                 when(dao.currentStatus(c, 10)).thenReturn(Optional.of(StatusPrijave.PODNESENA));
             });
             var docs = mockConstruction(DocumentDao.class, (dao, ctx) -> {
                 when(dao.lockPendingLatestForReview(c, 10, 100)).thenReturn(true);
                 when(dao.findById(c, 100)).thenReturn(Optional.of(new ApplicationDocument()));
                 when(dao.review(c, 100, StatusDokumenta.DOPUNA_TRAZENA, "Razlog", 2)).thenReturn(true);
             });
             var audits = mockConstruction(AuditDao.class)) {
            assertThrows(SQLException.class,
                    () -> new SupplementRequestService(() -> c).request(actor, 10, 100, "Razlog"));
            verify(c).rollback();
            verify(c, never()).commit();
            verifyNoInteractions(audits.constructed().getFirst());
        }
    }

    private static SupplementRequestDao.Context context(StatusPrijave status) {
        return new SupplementRequestDao.Context(status, StatusKonkursa.ZATVOREN, DateTimes.nowUtc().plusDays(2), DateTimes.nowUtc());
    }
}
