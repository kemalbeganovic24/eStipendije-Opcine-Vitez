package org.example.service;

import org.example.dao.AppealDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusZalbe;
import org.example.model.User;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.example.model.StatusZalbe.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class AppealServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 28, 12, 0);

    // H2 zamjena za UTC_TIMESTAMP(6) na samoj granici roka za žalbe.
    public static LocalDateTime utcTimestamp(int precision) {
        return NOW;
    }

    private static AppealDao.StudentRow row(LocalDateTime deadline, Long appealId) {
        return new AppealDao.StudentRow(1, "STIP-1", "Konkurs", "Kategorija", 5, 1, 3,
                new BigDecimal("50.00"), "OSTVARIO", deadline, NOW, appealId,
                appealId == null ? null : StatusZalbe.PODNESENA, null, null, null);
    }

    @Test
    void appealIsAllowedUntilDeadlineOnly() {
        assertTrue(AppealService.canAppeal(row(NOW.plusDays(1), null)));
        assertTrue(AppealService.canAppeal(row(NOW, null)));
        assertFalse(AppealService.canAppeal(row(NOW.minusSeconds(1), null)));
        assertFalse(AppealService.canAppeal(row(null, null)));
    }

    @Test
    void secondAppealOnTheSameListIsNotOffered() {
        assertFalse(AppealService.canAppeal(row(NOW.plusDays(1), 9L)));
    }

    @Test
    void textIsTrimmedAndValidated() {
        assertEquals("Neslažem se", AppealService.normalizeText("  Neslažem se \n", "x"));
        assertThrows(IllegalArgumentException.class, () -> AppealService.normalizeText("   ", "Unesite tekst."));
        assertThrows(IllegalArgumentException.class, () -> AppealService.normalizeText(null, "Unesite tekst."));
        assertThrows(IllegalArgumentException.class,
                () -> AppealService.normalizeText("a".repeat(AppealService.MAX_TEXT_LENGTH + 1), "x"));
    }

    @Nested
    class Workflow {
        private Connection keeper;
        private AppealService service;
        private SessionUser student;

        @BeforeEach
        void setup() throws IOException, SQLException {
            String url = "jdbc:h2:mem:ves152_" + UUID.randomUUID() + ";MODE=MySQL";
            keeper = DriverManager.getConnection(url);
            try (var sql = new InputStreamReader(AppealServiceTest.class.getResourceAsStream("appeals.sql"),
                    StandardCharsets.UTF_8)) {
                RunScript.execute(keeper, sql);
            }
            service = new AppealService(() -> DriverManager.getConnection(url));
            student = login(1, Role.STUDENT);
        }

        @AfterEach
        void cleanup() throws SQLException {
            Session.clear();
            if (keeper != null) keeper.close();
        }

        @Test
        void studentSeesOnlyOwnPublishedPreliminaryListAndCanSubmitAtDeadline() throws SQLException {
            var available = service.myAppeals(student);
            assertEquals(1, available.size());
            var row = available.getFirst();
            assertEquals(41, row.applicationId());
            assertEquals(51, row.rankListId());
            assertEquals(row.deadline(), row.now());
            assertTrue(AppealService.canAppeal(row));

            long id = service.submit(student, 41, 51, "  Nedostaju bodovi.  ");
            var submitted = service.myAppeals(student).getFirst();
            assertEquals(id, submitted.appealId());
            assertEquals(PODNESENA, submitted.appealStatus());
            assertEquals(NOW, submitted.submittedAt());
            assertFalse(AppealService.canAppeal(submitted));
            assertEquals("Nedostaju bodovi.", new AppealDao().findById(keeper, id).orElseThrow().getTekstZalbe());
        }

        @Test
        void anotherStudentsApplicationCannotBeUsedEvenWithValidListId() throws SQLException {
            assertThrows(SecurityException.class, () -> service.submit(student, 42, 52, "Tuđa prijava"));
            assertThrows(SecurityException.class, () -> service.submit(student, 999, 51, "Nepostojeća prijava"));
            var owner = login(2, Role.STUDENT);
            assertNull(service.myAppeals(owner).getFirst().appealId());
            assertTrue(service.submit(owner, 42, 52, "Moja žalba") > 0);
        }

        @Test
        void duplicateSubmissionLeavesOriginalAppealIntact() throws SQLException {
            long id = submit();
            var error = assertThrows(SQLException.class, () -> service.submit(student, 41, 51, "Druga žalba"));
            assertEquals("23505", error.getSQLState()); // H2 UNIQUE
            var saved = new AppealDao().findByApplicationId(keeper, 41);
            assertEquals(1, saved.size());
            assertEquals(id, saved.getFirst().getId());
            assertEquals("Žalba na bodove", saved.getFirst().getTekstZalbe());
        }

        @ParameterizedTest
        @CsvSource({
                "1062, 23000, Duplicate entry, Žalbu na ovu listu ste već podnijeli.",
                "1644, 45000, Rok za žalbe je istekao., Rok za žalbe je istekao."
        })
        void mysqlSubmissionErrorsAreReportedToStudent(int code, String state, String message, String expected)
                throws SQLException {
            try (var ignored = mockConstruction(AppealDao.class, (dao, context) -> {
                when(dao.studentOwnsApplication(any(), eq(41L), eq(student.id()))).thenReturn(true);
                when(dao.insert(any(), any())).thenThrow(new SQLException(message, state, code));
            })) {
                var connection = mock(Connection.class);
                var mysql = new AppealService(() -> connection);
                var error = assertThrows(IllegalArgumentException.class,
                        () -> mysql.submit(student, 41, 51, "Žalba na bodove"));
                assertEquals(expected, error.getMessage());
                verify(connection).rollback();
                verify(connection, never()).commit();
            }
        }

        @Test
        void reviewAndDecisionRequireActiveMembershipInTheRightCompetition() throws SQLException {
            long first = submit();
            long second = service.submit(login(2, Role.STUDENT), 42, 52, "Bodovi za sport");
            var reviewer = login(3, Role.KOMISIJA);
            assertEquals(List.of(first), visibleIds(reviewer));
            assertCannotDecide(reviewer, second, IllegalArgumentException.class);

            var inactive = login(4, Role.KOMISIJA);
            assertEquals(List.of(second), visibleIds(inactive));
            assertCannotDecide(inactive, first, IllegalArgumentException.class);

            var admin = login(5, Role.ADMIN);
            assertEquals(List.of(second, first), visibleIds(admin));
            assertCannotDecide(admin, first, SecurityException.class);
            assertTrue(service.review(admin).stream().allMatch(row -> row.status() == PODNESENA));
        }

        @Test
        void studentCannotReviewAndStaffCannotSubmitAppeals() throws SQLException {
            long id = submit();
            assertThrows(SecurityException.class, () -> service.review(student));
            assertCannotDecide(student, id, SecurityException.class);
            for (var role : List.of(Role.ADMIN, Role.KOMISIJA)) {
                var actor = login(2, role);
                assertThrows(SecurityException.class, () -> service.submit(actor, 42, 52, "Žalba"));
                assertThrows(SecurityException.class, () -> service.myAppeals(actor));
            }
        }

        @ParameterizedTest
        @CsvSource({"USVOJENA, true", "ODBIJENA, true", "USVOJENA, false", "ODBIJENA, false"})
        void decisionIsFinalAndVisibleToStudent(StatusZalbe decision, boolean startReview) throws SQLException {
            long id = submit();
            var reviewer = login(3, Role.KOMISIJA);
            if (startReview) {
                service.startReview(reviewer, id);
                assertEquals(U_OBRADI, service.review(reviewer).getFirst().status());
                assertThrows(IllegalArgumentException.class, () -> service.startReview(reviewer, id));
            }
            service.resolve(reviewer, id, decision, "  Bodovi su provjereni.  ");
            var resolved = service.review(reviewer).getFirst();
            assertEquals(decision, resolved.status());
            assertEquals("Bodovi su provjereni.", resolved.decision());
            assertEquals("Ema Emić", resolved.resolver());

            var opposite = decision == USVOJENA ? ODBIJENA : USVOJENA;
            assertThrows(IllegalArgumentException.class, () -> service.resolve(reviewer, id, opposite, "Izmjena"));
            assertThrows(IllegalArgumentException.class, () -> service.resolve(reviewer, id, decision, "Novi razlog"));
            assertThrows(IllegalArgumentException.class, () -> service.startReview(reviewer, id));
            assertEquals(List.of(resolved), service.review(reviewer));
            var result = service.myAppeals(login(1, Role.STUDENT)).getFirst();
            assertEquals(decision, result.appealStatus());
            assertEquals(resolved.decision(), result.decision());
            assertFalse(AppealService.canAppeal(result));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"  \t\n"})
        void bothDecisionsRequireAnExplanation(String reason) throws SQLException {
            long id = submit();
            var reviewer = login(3, Role.KOMISIJA);
            service.startReview(reviewer, id);
            for (var decision : List.of(USVOJENA, ODBIJENA)) {
                var error = assertThrows(IllegalArgumentException.class,
                        () -> service.resolve(reviewer, id, decision, reason));
                assertEquals("Obrazloženje odluke je obavezno.", error.getMessage());
            }
            var pending = service.review(reviewer).getFirst();
            assertEquals(U_OBRADI, pending.status());
            assertNull(pending.decision());
            assertNull(pending.resolver());
        }

        @ParameterizedTest
        @NullSource
        @EnumSource(value = StatusZalbe.class, names = {"PODNESENA", "U_OBRADI"})
        void pendingStatusesAreNotDecisions(StatusZalbe decision) throws SQLException {
            long id = submit();
            var reviewer = login(3, Role.KOMISIJA);
            assertThrows(IllegalArgumentException.class, () -> service.resolve(reviewer, id, decision, "Razlog"));
            assertEquals(PODNESENA, service.review(reviewer).getFirst().status());
        }

        private long submit() throws SQLException {
            return service.submit(student, 41, 51, "Žalba na bodove");
        }

        private List<Long> visibleIds(SessionUser actor) throws SQLException {
            return service.review(actor).stream().map(AppealDao.ReviewRow::appealId).toList();
        }

        private void assertCannotDecide(SessionUser actor, long id, Class<? extends RuntimeException> error) {
            assertThrows(error, () -> service.startReview(actor, id));
            assertThrows(error, () -> service.resolve(actor, id, USVOJENA, "Razlog"));
        }

        private SessionUser login(long id, Role role) {
            User user = new User();
            user.setId(id);
            user.setIme("Test");
            user.setPrezime("Korisnik");
            user.setKorisnickoIme("test" + id);
            Session.setCurrentUser(new AuthUser(user, role));
            return Session.getCurrentUser();
        }
    }
}
