package org.example.service;

import org.example.dao.AuditLogDao.Filter;
import org.example.dao.AuditLogDao.Row;
import org.example.dao.UserDao;
import org.example.model.SessionUser;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

class AuditLogServiceTest {
    private static final Filter ALL = new Filter(null, null, null, null, null);
    private static final LocalDateTime FROM = LocalDateTime.of(2026, 5, 10, 9, 0);
    private static final LocalDateTime TO = FROM.plusHours(4);

    private Connection keeper;
    private AuditLogService service;
    private SessionUser admin;

    @BeforeEach
    void setup() throws SQLException, IOException {
        String url = "jdbc:h2:mem:audit_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        try (var sql = new InputStreamReader(AuditLogServiceTest.class.getResourceAsStream("audit-log.sql"),
                StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        service = new AuditLogService(() -> DriverManager.getConnection(url));
        admin = login(1);
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @Test
    void unfilteredLogIncludesSystemEventsAndIgnoresBlankFilters() throws SQLException {
        var rows = service.find(admin, ALL);
        assertEquals(List.of(9L, 8L, 7L, 6L, 5L, 4L, 3L, 2L, 1L), rows.stream().map(Row::id).toList());
        assertEquals(rows, service.find(admin, new Filter("", "  ", "\t", null, null)));
        assertEquals("SISTEM", rows.getFirst().role());
        assertNull(rows.getFirst().entityId());
        assertEquals("Ema Ivić (student03)", rows.get(1).user());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Din", "Delić", " lan0 ", "Dino Delić"})
    void searchesByFirstNameLastNameOrUsername(String user) throws SQLException {
        assertIds(new Filter(null, null, user, null, null), 3L);
    }

    @Test
    void actionMustMatchExactlyEvenWhenAnotherActionSharesItsPrefix() throws SQLException {
        assertIds(new Filter(" LOGIN ", null, null, null, null), 8L);
        assertIds(new Filter("LOG", null, null, null, null));
    }

    @Test
    void entitySupportsPartialMatchesAcrossUsersAndActions() throws SQLException {
        assertIds(new Filter(null, " rijav ", null, null, null), 7L, 6L, 4L, 3L, 2L, 1L);
    }

    @Test
    void wildcardCharactersInSearchTextAreLiteral() throws SQLException {
        assertIds(new Filter(null, null, "_", null, null), 7L, 6L, 5L, 4L, 2L, 1L);
        assertIds(new Filter(null, "%", null, null, null));
    }

    @Test
    void intervalIncludesBothEndpointsButExcludesAdjacentMicroseconds() throws SQLException {
        assertIds(new Filter(null, null, null, FROM, TO), 6L, 5L, 4L, 3L, 2L);
        assertIds(new Filter(null, null, null, TO, TO), 6L);
    }

    @Test
    void eitherTimeBoundCanBeOmitted() throws SQLException {
        assertIds(new Filter(null, null, null, TO, null), 9L, 8L, 7L, 6L);
        assertIds(new Filter(null, null, null, null, FROM), 2L, 1L);
    }

    @Test
    void combinesAllFiltersAndReturnsNoRowsForIncompatibleCriteria() throws SQLException {
        assertIds(new Filter("UPDATE", "prijave", "Ana", FROM, TO), 6L, 2L);
        assertIds(new Filter("INSERT", "prijave", "Dino", FROM, TO));
    }

    @Test
    void rejectsReversedIntervalBeforeOpeningConnection() {
        var filter = new Filter(null, null, null, TO, FROM);
        assertThrows(IllegalArgumentException.class, () -> withoutDatabase().find(admin, filter));
    }

    @Test
    void limitsToLatest500MatchingRowsAfterFiltering() throws SQLException {
        try (var statement = keeper.createStatement()) {
            assertEquals(501, statement.executeUpdate("""
                    INSERT INTO audit_log (id, uloga_snapshot, akcija, entitet, vrijeme_akcije)
                    SELECT X, 'SISTEM', 'BACKUP', 'backup', TIMESTAMP '2026-05-11 00:00:00'
                    FROM SYSTEM_RANGE(10, 510)
                    """));
        }
        var expected = LongStream.range(0, 500).map(i -> 510 - i).boxed().toList();
        assertEquals(expected, ids(ALL));
        assertEquals(expected, ids(new Filter("BACKUP", null, null, null, null)));
        assertIds(new Filter("LOGIN", null, null, null, null), 8L);
    }

    @ParameterizedTest
    @ValueSource(longs = {2, 3})
    void committeeAndStudentCannotReadEvenTheirOwnEvents(long userId) throws SQLException {
        var user = login(userId);
        var filter = new Filter(null, null, user.korisnickoIme(), null, null);
        assertThrows(SecurityException.class, () -> withoutDatabase().find(user, filter));
    }

    @Test
    void rejectsMissingAndExpiredSessions() {
        Session.clear();
        assertThrows(SecurityException.class, () -> withoutDatabase().find(null, ALL));
        assertThrows(SecurityException.class, () -> withoutDatabase().find(admin, ALL));
    }

    @Test
    void newLoginInvalidatesPreviousSessionEvenForSameAdministrator() throws SQLException {
        var current = login(1);
        assertThrows(SecurityException.class, () -> withoutDatabase().find(admin, ALL));
        assertFalse(service.find(current, ALL).isEmpty());
    }

    @Test
    void discardsResultsIfSessionExpiresDuringSearch() {
        var expiring = new AuditLogService(() -> {
            Session.clear();
            return DriverManager.getConnection(keeper.getMetaData().getURL());
        });
        assertThrows(SecurityException.class, () -> expiring.find(admin, ALL));
    }

    private SessionUser login(long id) throws SQLException {
        Session.setCurrentUser(new UserDao().findById(keeper, id).orElseThrow());
        return Session.getCurrentUser();
    }

    private static AuditLogService withoutDatabase() {
        return new AuditLogService(() -> fail("Provjera mora odbiti zahtjev prije pristupa bazi."));
    }

    private List<Long> ids(Filter filter) throws SQLException {
        return service.find(admin, filter).stream().map(Row::id).toList();
    }

    private void assertIds(Filter filter, Long... expected) throws SQLException {
        assertEquals(List.of(expected), ids(filter));
    }
}
