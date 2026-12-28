package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.dao.ApplicationDao;
import org.example.dao.AuditDao;
import org.example.dao.DocumentDao;
import org.example.dao.StudentDao;
import org.example.dao.SupplementRequestDao;
import org.example.dao.UserDao;
import org.example.model.ApplicationDocument;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.Role;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.model.Student;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SupplementReplacementTest {
    @TempDir Path directory;

    @AfterEach
    void logout() {
        Session.clear();
    }

    @Test
    void replacementAndViewingRequestsRequireStudentSession() {
        var service = new ApplicationService(() -> { throw new AssertionError("Unexpected connection"); }, directory);
        var reviewer = SupplementRequestServiceTest.login(2, Role.KOMISIJA);
        assertThrows(SecurityException.class, () -> service.replaceSupplement(reviewer, 100, null));
        assertThrows(SecurityException.class, () -> service.supplementRequests(reviewer));
        var admin = SupplementRequestServiceTest.login(1, Role.ADMIN);
        assertThrows(SecurityException.class, () -> service.replaceSupplement(admin, 100, null));
        var student = SupplementRequestServiceTest.login(3, Role.STUDENT);
        Session.clear();
        assertThrows(SecurityException.class, () -> service.replaceSupplement(student, 100, null));
    }

    @Test
    void lastReplacementCreatesNewVersionAndReturnsToReview() throws Exception {
        checkUpload(false);
    }

    @Test
    void remainingRequestsKeepApplicationInSupplementStatus() throws Exception {
        checkUpload(true);
    }

    private void checkUpload(boolean remaining) throws Exception {
        var actor = SupplementRequestServiceTest.login(3, Role.STUDENT);
        var c = mock(Connection.class);
        Path source = realPdf();
        try (var users = mockConstruction(UserDao.class, (dao, ctx) ->
                     when(dao.lockActiveAccount(c, 3, Role.STUDENT)).thenReturn(Optional.of("hash")));
             var students = mockConstruction(StudentDao.class, (dao, ctx) ->
                     when(dao.findByUserId(c, 3)).thenReturn(Optional.of(student())));
             var requests = mockConstruction(SupplementRequestDao.class, (dao, ctx) -> {
                 when(dao.lockReplacement(c, 30, 100)).thenReturn(Optional.of(replacement()));
                 when(dao.hasOutstanding(c, 10)).thenReturn(remaining);
                 when(dao.findForStudent(c, 30)).thenReturn(List.of());
             });
             var documents = mockConstruction(DocumentDao.class, (dao, ctx) -> {
                 when(dao.findRequirementById(c, 4)).thenReturn(Optional.of(requirement()));
                 when(dao.insertPdf(eq(c), eq("replacement.pdf"), anyString(), anyString(), anyLong(),
                         eq("application/pdf"), matches("[0-9a-f]{64}"), eq(3L))).thenReturn(200L);
                 when(dao.insert(eq(c), any(ApplicationDocument.class))).thenReturn(101L);
             });
             var applications = mockConstruction(ApplicationDao.class, (dao, ctx) ->
                     when(dao.updateStatus(c, 10, StatusPrijave.DOPUNA_TRAZENA, StatusPrijave.U_PROVJERI)).thenReturn(true));
             var audits = mockConstruction(AuditDao.class)) {
            var service = new ApplicationService(() -> c, directory.resolve("store"));
            var result = service.replaceSupplement(actor, 100, source);
            assertEquals(remaining ? StatusPrijave.DOPUNA_TRAZENA : StatusPrijave.U_PROVJERI, result.status());
            var documentsDao = documents.constructed().getFirst();
            var captor = ArgumentCaptor.forClass(ApplicationDocument.class);
            verify(documentsDao).insert(eq(c), captor.capture());
            var inserted = captor.getValue();
            assertEquals(10L, inserted.getPrijavaId());
            assertEquals(4L, inserted.getZahtjevDokumentaId());
            assertEquals(42L, inserted.getClanDomacinstvaId());
            assertEquals(3, inserted.getRedniBroj());
            assertEquals(2, inserted.getVerzija());
            assertEquals(200L, inserted.getPdfDatotekaId());
            verify(applications.constructed().getFirst(), times(remaining ? 0 : 1))
                    .updateStatus(c, 10, StatusPrijave.DOPUNA_TRAZENA, StatusPrijave.U_PROVJERI);
            verify(c).commit();
            assertTrue(Files.exists(source));
            try (var copies = Files.list(directory.resolve("store/prijava-10"))) {
                assertEquals(1, copies.count());
            }
        }
    }

    @Test
    void rejectsForeignOrStaleRequestExpiredDeadlineInvalidPdfAndRollsBackFailedInsert() throws Exception {
        var actor = SupplementRequestServiceTest.login(3, Role.STUDENT);
        var c = mock(Connection.class);
        Path source = realPdf();
        Path invalid = Files.writeString(directory.resolve("invalid.pdf"), "not a PDF");
        try (var users = mockConstruction(UserDao.class, (dao, ctx) ->
                     when(dao.lockActiveAccount(c, 3, Role.STUDENT)).thenReturn(Optional.of("hash")));
             var students = mockConstruction(StudentDao.class, (dao, ctx) ->
                     when(dao.findByUserId(c, 3)).thenReturn(Optional.of(student())));
             var requests = mockConstruction(SupplementRequestDao.class);
             var documents = mockConstruction(DocumentDao.class, (dao, ctx) ->
                     when(dao.findRequirementById(c, 4)).thenReturn(Optional.of(requirement())));
             var applications = mockConstruction(ApplicationDao.class);
             var audits = mockConstruction(AuditDao.class)) {
            var service = new ApplicationService(() -> c, directory.resolve("store"));
            assertThrows(IllegalArgumentException.class, () -> service.replaceSupplement(actor, 100, source));
            verify(c).rollback();
            verify(c, never()).commit();
            verifyNoInteractions(documents.constructed().getFirst());
        }
        for (int scenario = 0; scenario < 3; scenario++) {
            final int condition = scenario;
            Connection transaction = mock(Connection.class);
            try (var users = mockConstruction(UserDao.class, (dao, ctx) ->
                         when(dao.lockActiveAccount(transaction, 3, Role.STUDENT)).thenReturn(Optional.of("hash")));
                 var students = mockConstruction(StudentDao.class, (dao, ctx) ->
                         when(dao.findByUserId(transaction, 3)).thenReturn(Optional.of(student())));
                 var requests = mockConstruction(SupplementRequestDao.class, (dao, ctx) ->
                         when(dao.lockReplacement(transaction, 30, 100)).thenReturn(Optional.of(condition == 0
                                 ? new SupplementRequestDao.Replacement(10, 4, 42L, 3, 1, StatusKonkursa.ZATVOREN,
                                 DateTimes.nowUtc().minusDays(1), DateTimes.nowUtc()) : replacement())));
                 var documents = mockConstruction(DocumentDao.class, (dao, ctx) -> {
                     when(dao.findRequirementById(transaction, 4)).thenReturn(Optional.of(requirement()));
                     when(dao.insertPdf(eq(transaction), anyString(), anyString(), anyString(), anyLong(), anyString(),
                             anyString(), anyLong())).thenReturn(200L);
                     when(dao.insert(eq(transaction), any())).thenThrow(new SQLException("test insert failure"));
                 });
                 var applications = mockConstruction(ApplicationDao.class);
                 var audits = mockConstruction(AuditDao.class)) {
                var service = new ApplicationService(() -> transaction, directory.resolve("failed-" + condition));
                if (condition == 2) {
                    assertThrows(SQLException.class, () -> service.replaceSupplement(actor, 100, source));
                } else {
                    assertThrows(IllegalArgumentException.class,
                            () -> service.replaceSupplement(actor, 100, condition == 1 ? invalid : source));
                }
                verify(transaction).rollback();
                verify(transaction, never()).commit();
                Path store = directory.resolve("failed-" + condition);
                if (Files.exists(store)) {
                    try (var files = Files.walk(store)) {
                        assertEquals(0, files.filter(Files::isRegularFile).count());
                    }
                }
            }
        }
    }

    private Path realPdf() throws Exception {
        Path source = directory.resolve("replacement.pdf");
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.addPage(new PDPage());
            pdf.save(source.toFile());
        }
        return source;
    }

    private static Student student() {
        Student student = new Student();
        student.setId(30L);
        return student;
    }

    private static RequiredDocument requirement() {
        return new RequiredDocument(1L, null, 1, true, null, null, null,
                null, OdnosiSeNa.CLAN_DOMACINSTVA, null, true);
    }

    private static SupplementRequestDao.Replacement replacement() {
        return new SupplementRequestDao.Replacement(10, 4, 42L, 3, 1,
                StatusKonkursa.ZATVOREN, DateTimes.nowUtc().plusDays(2), DateTimes.nowUtc());
    }
}
