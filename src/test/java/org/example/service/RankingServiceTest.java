package org.example.service;

import org.example.dao.RankingDao.ListInfo;
import org.example.dao.RankingDao.Row;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;
import org.example.model.User;
import org.example.service.RankingService.ListType;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.example.service.RankingService.ListType.KONACNA;
import static org.example.service.RankingService.ListType.PRELIMINARNA;
import static org.junit.jupiter.api.Assertions.*;

class RankingServiceTest {
    private Connection keeper;
    private RankingService service;
    private SessionUser admin;

    @BeforeEach
    void setup() throws SQLException, IOException {
        String url = "jdbc:h2:mem:ves150_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        try (var sql = new InputStreamReader(RankingServiceTest.class.getResourceAsStream("rankings.sql"),
                StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        service = new RankingService(() -> DriverManager.getConnection(url));
        admin = login(7L, Role.ADMIN);
    }

    private static SessionUser login(long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setKorisnickoIme("test" + id);
        user.setIme("Test");
        user.setPrezime("Korisnik");
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @ParameterizedTest
    @EnumSource(ListType.class)
    void generatesDraftForScoredApplicationsInSelectedCategoryUsingFinalPoints(ListType type) throws SQLException {
        var generated = service.generate(admin, 10, type);
        var versions = service.versions(admin, 10);
        assertEquals(1, versions.size());
        var draft = versions.getFirst();
        assertEquals(generated.listId(), draft.id());
        assertEquals(1, draft.version());
        assertEquals(type.name(), draft.type());
        assertEquals("NACRT", draft.status());
        assertEquals(2, generated.quota());
        assertEquals(List.of(101L, 102L, 103L, 104L), generated.entries().stream()
                .map(entry -> entry.candidate().applicationId()).toList());

        var rows = service.items(admin, draft.id());
        assertEquals(List.of("P-1", "P-2", "P-3", "P-4"), rows.stream().map(Row::protocol).toList());
        assertEquals(List.of(1, 2, 3, 4), rows.stream().map(Row::position).toList());
        assertEquals(List.of(new BigDecimal("90.25"), new BigDecimal("80.00"),
                new BigDecimal("80.00"), new BigDecimal("0.00")), rows.stream().map(Row::total).toList());
        assertEquals(List.of("OSTVARIO", "OSTVARIO", "ISPOD_CRTE", "ISPOD_CRTE"),
                rows.stream().map(Row::status).toList());
        assertNull(rows.getFirst().tieBreaker());
        assertNull(rows.get(1).tieBreaker());
        assertEquals("VISI_PROSJEK", rows.get(2).tieBreaker());
        assertNull(rows.getLast().tieBreaker());
    }

    @ParameterizedTest
    @EnumSource(value = StatusPrijave.class, mode = EnumSource.Mode.EXCLUDE,
            names = {"PROVJERENA", "BODOVANA", "NA_RANG_LISTI"})
    void ineligibleStatusExcludesEvenTheHighestScoringApplication(StatusPrijave status) throws SQLException {
        try (var ps = keeper.prepareStatement("UPDATE prijave SET status = ? WHERE id = 101")) {
            ps.setString(1, status.name());
            assertEquals(1, ps.executeUpdate());
        }
        var generated = service.generate(admin, 10, KONACNA);
        var rows = service.items(admin, generated.listId());
        assertEquals(List.of("P-2", "P-3", "P-4"), rows.stream().map(Row::protocol).toList());
        assertEquals(List.of("OSTVARIO", "OSTVARIO", "ISPOD_CRTE"), rows.stream().map(Row::status).toList());
    }

    @Test
    void emptyCategoryDoesNotCreateAVersion() throws SQLException {
        assertThrows(IllegalArgumentException.class, () -> service.generate(admin, 30, PRELIMINARNA));
        assertTrue(service.versions(admin, 30).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"1, 1", "2, 2", "4, 4", "5, 4"})
    void quotaAwardsOnlyTopPositionsAndKeepsRemainingCandidates(long quota, int winners) throws SQLException {
        try (var ps = keeper.prepareStatement("UPDATE kategorije_stipendija SET kvota_stipendija = ? WHERE id = 10")) {
            ps.setLong(1, quota);
            assertEquals(1, ps.executeUpdate());
        }
        var generated = service.generate(admin, 10, PRELIMINARNA);
        assertEquals(quota, generated.quota());
        var rows = service.items(admin, generated.listId());
        assertEquals(4, rows.size());
        for (int i = 0; i < rows.size(); i++) {
            assertEquals(i < winners ? "OSTVARIO" : "ISPOD_CRTE", rows.get(i).status(), "Pozicija " + (i + 1));
        }
    }

    @Test
    void competitionRuleUsesIncomePerMemberToDecideLastScholarship() throws SQLException {
        execute("""
                INSERT INTO pravila_izjednacenja VALUES
                    (1, NULL, 1, 'NIZI_PRIHOD_PO_CLANU'), (1, 20, 1, 'VISI_PROSJEK')
                """);
        var generated = service.generate(admin, 10, KONACNA);
        var rows = service.items(admin, generated.listId());
        assertEquals(new BigDecimal("300.00"), rows.get(1).incomePerMember());
        assertEquals(new BigDecimal("500.00"), rows.get(2).incomePerMember());
        assertCutoff(rows, "P-3", "P-2", "NIZI_PRIHOD_PO_CLANU");
    }

    @ParameterizedTest
    @CsvSource({
            "VISA_GODINA_STUDIJA, RANIJE_VRIJEME_PRIJAVE, P-3, P-2",
            "RANIJE_VRIJEME_PRIJAVE, VISA_GODINA_STUDIJA, P-2, P-3"
    })
    void categoryRulesOverrideCompetitionAndFollowPriorityInsteadOfInsertionOrder(
            String first, String second, String winner, String below) throws SQLException {
        execute("INSERT INTO pravila_izjednacenja VALUES (1, NULL, 1, 'VISI_PROSJEK')");
        try (var ps = keeper.prepareStatement("INSERT INTO pravila_izjednacenja VALUES (1, 10, 2, ?), (1, 10, 1, ?)")) {
            ps.setString(1, second);
            ps.setString(2, first);
            ps.executeUpdate();
        }
        var generated = service.generate(admin, 10, PRELIMINARNA);
        assertCutoff(service.items(admin, generated.listId()), winner, below, first);
    }

    @Test
    void unresolvedTieKeepsStableCutoffWithoutInventingATieBreaker() throws SQLException {
        execute("INSERT INTO pravila_izjednacenja VALUES (1, 10, 1, 'VISI_PROSJEK')");
        execute("UPDATE prijave SET prosjek_ocjena_snapshot = 9.50 WHERE id = 103");

        var preliminary = service.generate(admin, 10, PRELIMINARNA);
        var revised = service.generate(admin, 10, KONACNA);
        var rows = service.items(admin, preliminary.listId());
        assertCutoff(rows, "P-2", "P-3", null);
        assertEquals(rows, service.items(admin, revised.listId()));
    }

    @Test
    void newVersionsUseUpdatedScoresAndKeepPublishedAndDraftSnapshots() throws SQLException {
        var first = service.generate(admin, 10, PRELIMINARNA);
        service.confirm(admin, first.listId());
        service.publish(admin, first.listId());
        var published = service.versions(admin, 10).getFirst();
        assertEquals("OBJAVLJENA", published.status());
        var original = service.items(admin, first.listId());
        assertEquals("Ana", original.getFirst().firstName());

        execute("""
                UPDATE bodovi_prijave SET korigovani_bodovi = 5, konacni_bodovi = 5
                WHERE prijava_id = 101 AND kriterij_id = 1
                """);
        execute("UPDATE korisnici SET ime = 'Anita' WHERE id = 1");
        var second = service.generate(admin, 10, KONACNA);
        var revised = service.items(admin, second.listId());
        assertEquals(List.of("P-2", "P-3", "P-1", "P-4"), revised.stream().map(Row::protocol).toList());
        assertEquals("Anita", revised.get(2).firstName());
        assertEquals(new BigDecimal("25.00"), revised.get(2).total());
        assertEquals("ISPOD_CRTE", revised.get(2).status());

        execute("UPDATE kategorije_stipendija SET kvota_stipendija = 3 WHERE id = 10");
        var third = service.generate(admin, 10, KONACNA);
        assertEquals("OSTVARIO", service.items(admin, third.listId()).get(2).status());
        assertEquals(List.of(1, 2, 3), List.of(first.version(), second.version(), third.version()));
        var versions = service.versions(admin, 10);
        assertEquals(List.of(third.listId(), second.listId(), first.listId()),
                versions.stream().map(ListInfo::id).toList());
        assertEquals(List.of(3, 2, 1), versions.stream().map(ListInfo::version).toList());
        assertEquals(List.of("KONACNA", "KONACNA", "PRELIMINARNA"), versions.stream().map(ListInfo::type).toList());
        assertEquals(published, versions.getLast());
        assertEquals(original, service.items(admin, first.listId()));
        assertEquals(revised, service.items(admin, second.listId()));
    }

    @Test
    void categoriesHaveIndependentVersionNumbersAndQuotas() throws SQLException {
        var first = service.generate(admin, 10, PRELIMINARNA);
        var other = service.generate(admin, 20, PRELIMINARNA);
        assertEquals(1, other.version());
        assertEquals(1, other.quota());
        assertNotEquals(first.listId(), other.listId());
        var rows = service.items(admin, other.listId());
        assertEquals(1, rows.size());
        assertEquals("P-6", rows.getFirst().protocol());
        assertEquals("OSTVARIO", rows.getFirst().status());
        assertEquals(List.of(first.listId()), service.versions(admin, 10).stream().map(ListInfo::id).toList());
    }

    @ParameterizedTest
    @EnumSource(ListType.class)
    void draftMustBeConfirmedBeforePublicationAndKeepsBothAdministrators(ListType type) throws SQLException {
        long id = service.generate(admin, 10, type).listId();
        var items = service.items(admin, id);
        assertPublication(id, "NACRT", null, null);

        assertThrows(IllegalArgumentException.class, () -> service.publish(admin, id));
        assertPublication(id, "NACRT", null, null);

        service.confirm(admin, id);
        assertPublication(id, "POTVRDJENA", admin.id(), null);
        var publisher = login(8L, Role.ADMIN);
        assertThrows(IllegalArgumentException.class, () -> service.confirm(publisher, id));
        assertPublication(id, "POTVRDJENA", admin.id(), null);

        service.publish(publisher, id);
        assertPublication(id, "OBJAVLJENA", admin.id(), publisher.id());
        assertEquals(items, service.items(publisher, id));
    }

    @ParameterizedTest
    @EnumSource(ListType.class)
    void publishedRankingCannotBeReconfirmedOrRepublished(ListType type) throws SQLException {
        long id = service.generate(admin, 10, type).listId();
        service.confirm(admin, id);
        service.publish(admin, id);
        var versions = service.versions(admin, 10);
        var items = service.items(admin, id);

        var other = login(8L, Role.ADMIN);
        assertThrows(IllegalArgumentException.class, () -> service.confirm(other, id));
        assertThrows(IllegalArgumentException.class, () -> service.publish(other, id));
        assertPublication(id, "OBJAVLJENA", admin.id(), admin.id());
        assertEquals(versions, service.versions(other, 10));
        assertEquals(items, service.items(other, id));
    }

    @Test
    void missingListCannotChangeAnExistingDraftOrConfirmedList() throws SQLException {
        long id = service.generate(admin, 10, KONACNA).listId();
        assertThrows(IllegalArgumentException.class, () -> service.confirm(admin, id + 1));
        assertPublication(id, "NACRT", null, null);
        service.confirm(admin, id);
        assertThrows(IllegalArgumentException.class, () -> service.publish(admin, id + 1));
        assertPublication(id, "POTVRDJENA", admin.id(), null);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"KOMISIJA", "STUDENT"})
    void onlyAdministratorsCanConfirmOrPublish(Role role) throws SQLException {
        long draft = service.generate(admin, 10, PRELIMINARNA).listId();
        long confirmed = service.generate(admin, 20, KONACNA).listId();
        service.confirm(admin, confirmed);

        var actor = login(9L, role);
        assertThrows(SecurityException.class, () -> service.confirm(actor, draft));
        assertThrows(SecurityException.class, () -> service.publish(actor, confirmed));
        assertPublication(draft, "NACRT", null, null);
        assertPublication(confirmed, "POTVRDJENA", admin.id(), null);
    }

    @Test
    void absentExpiredOrReplacedAdminSessionCannotConfirmOrPublish() throws SQLException {
        long draft = service.generate(admin, 10, PRELIMINARNA).listId();
        long confirmed = service.generate(admin, 20, KONACNA).listId();
        service.confirm(admin, confirmed);

        Session.clear();
        assertThrows(SecurityException.class, () -> service.confirm(null, draft));
        assertThrows(SecurityException.class, () -> service.publish(null, confirmed));
        assertThrows(SecurityException.class, () -> service.confirm(admin, draft));
        assertThrows(SecurityException.class, () -> service.publish(admin, confirmed));
        login(admin.id(), Role.ADMIN);
        assertThrows(SecurityException.class, () -> service.confirm(admin, draft));
        assertThrows(SecurityException.class, () -> service.publish(admin, confirmed));
        assertPublication(draft, "NACRT", null, null);
        assertPublication(confirmed, "POTVRDJENA", admin.id(), null);
    }

    private void assertPublication(long id, String status, Long confirmedBy, Long publishedBy) throws SQLException {
        try (var ps = keeper.prepareStatement("""
                SELECT status, potvrdio_korisnik_id, objavio_korisnik_id
                FROM rang_liste WHERE id = ?
                """)) {
            ps.setLong(1, id);
            try (var row = ps.executeQuery()) {
                assertTrue(row.next());
                assertEquals(status, row.getString("status"));
                assertEquals(confirmedBy, row.getObject("potvrdio_korisnik_id", Long.class));
                assertEquals(publishedBy, row.getObject("objavio_korisnik_id", Long.class));
            }
        }
    }

    private static void assertCutoff(List<Row> rows, String winner, String below, String rule) {
        assertEquals(winner, rows.get(1).protocol());
        assertEquals("OSTVARIO", rows.get(1).status());
        assertNull(rows.get(1).tieBreaker());
        assertEquals(below, rows.get(2).protocol());
        assertEquals("ISPOD_CRTE", rows.get(2).status());
        assertEquals(rule, rows.get(2).tieBreaker());
    }

    private void execute(String sql) throws SQLException {
        try (var statement = keeper.createStatement()) {
            statement.executeUpdate(sql);
        }
    }
}
