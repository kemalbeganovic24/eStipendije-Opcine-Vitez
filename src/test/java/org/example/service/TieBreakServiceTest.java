package org.example.service;

import org.example.dao.RankingDao;
import org.example.dao.TieBreakDao.Competition;
import org.example.dao.TieBreakDao.Rule;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.service.Ranking.Candidate;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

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

import static org.example.service.Ranking.TieBreaker.*;
import static org.junit.jupiter.api.Assertions.*;

class TieBreakServiceTest {
    private final RankingDao ranking = new RankingDao();
    private Connection keeper;
    private TieBreakService service;

    @BeforeEach
    void setup() throws SQLException, IOException {
        String url = "jdbc:h2:mem:tie_break_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        try (var sql = new InputStreamReader(TieBreakServiceTest.class.getResourceAsStream("tie-break-rules.sql"),
                StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        service = new TieBreakService(() -> DriverManager.getConnection(url));
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "KOMISIJA"})
    void listsCompetitionsNewestFirstIncludingThoseWithoutRules(Role role) throws SQLException {
        assertEquals(List.of(
                new Competition(3, "Bez pravila"),
                new Competition(2, "Drugi konkurs"),
                new Competition(1, "Općinske stipendije")
        ), service.competitions(login(role)));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "KOMISIJA"})
    void showsGeneralRulesThenCategoriesByNameAndNumericPriority(Role role) throws SQLException {
        var actor = login(role);
        assertEquals(List.of(
                new Rule(1, null, null, 1, "NIZI_PRIHOD_PO_CLANU"),
                new Rule(1, null, null, 3, "RANIJE_VRIJEME_PRIJAVE"),
                new Rule(1, 11L, "Sport", 1, "VISA_GODINA_STUDIJA"),
                new Rule(1, 11L, "Sport", 2, "NIZI_PRIHOD_PO_CLANU"),
                new Rule(1, 10L, "Uspjeh", 2, "RANIJE_VRIJEME_PRIJAVE"),
                new Rule(1, 10L, "Uspjeh", 10, "VISI_PROSJEK")
        ), service.rules(actor, 1));
        assertEquals(List.of(new Rule(2, 20L, "Uspjeh", 1, "VISA_GODINA_STUDIJA")), service.rules(actor, 2));
        assertTrue(service.rules(actor, 3).isEmpty());
    }

    @Test
    void categoryRulesReplaceGeneralRulesAndStayWithinSelectedCompetition() throws SQLException {
        assertEquals(List.of(RANIJE_VRIJEME_PRIJAVE, VISI_PROSJEK), ranking.findTieBreakers(keeper, 1, 10));
        assertEquals(List.of(VISA_GODINA_STUDIJA, NIZI_PRIHOD_PO_CLANU), ranking.findTieBreakers(keeper, 1, 11));
        assertEquals(List.of(VISA_GODINA_STUDIJA), ranking.findTieBreakers(keeper, 2, 20));
    }

    @Test
    void categoryWithoutRulesInheritsOnlyItsOwnCompetitionRules() throws SQLException {
        assertEquals(List.of(NIZI_PRIHOD_PO_CLANU, RANIJE_VRIJEME_PRIJAVE), ranking.findTieBreakers(keeper, 1, 12));
        assertTrue(ranking.findTieBreakers(keeper, 2, 21).isEmpty());
    }

    @Test
    void emptyConfigurationUsesDefaultPrioritiesOnlyWhenRanking() throws SQLException {
        assertTrue(service.rules(login(Role.ADMIN), 3).isEmpty());
        var rules = ranking.findTieBreakers(keeper, 3, 30);
        assertTrue(rules.isEmpty());

        var entries = Ranking.rank(List.of(
                candidate(1, 8, 100, 5, 1),
                candidate(2, 9, 300, 5, 1),
                candidate(3, 9, 200, 2, 1),
                candidate(4, 9, 200, 3, 3),
                candidate(5, 9, 200, 3, 2)
        ), rules);
        assertEquals(List.of(5L, 4L, 3L, 2L, 1L), entries.stream().map(e -> e.candidate().applicationId()).toList());
        assertEquals(List.of(RANIJE_VRIJEME_PRIJAVE, VISA_GODINA_STUDIJA, NIZI_PRIHOD_PO_CLANU, VISI_PROSJEK),
                entries.stream().skip(1).map(Ranking.Entry::appliedTieBreaker).toList());
    }

    @Test
    void studentCannotListCompetitionsOrReadRules() {
        assertDenied(login(Role.STUDENT));
    }

    @Test
    void logoutInvalidatesAccessAndAnonymousRequestsAreDenied() {
        var admin = login(Role.ADMIN);
        Session.clear();
        assertDenied(admin);
        assertDenied(null);
    }

    @Test
    void previousSessionCannotReadRulesAfterAnotherAuthorizedUserLogsIn() throws SQLException {
        var admin = login(Role.ADMIN);
        var reviewer = login(Role.KOMISIJA);
        assertDenied(admin);
        assertFalse(service.rules(reviewer, 1).isEmpty());
    }

    private void assertDenied(SessionUser actor) {
        var guarded = new TieBreakService(() -> fail("Nedozvoljen zahtjev ne smije pristupiti bazi."));
        assertThrows(SecurityException.class, () -> guarded.competitions(actor));
        assertThrows(SecurityException.class, () -> guarded.rules(actor, 1));
    }

    private static Candidate candidate(long id, int average, int income, int year, int day) {
        return new Candidate(id, BigDecimal.TEN, BigDecimal.valueOf(average), BigDecimal.valueOf(income),
                year, LocalDateTime.of(2026, 10, day, 12, 0), "Test", "Kandidat");
    }

    private static SessionUser login(Role role) {
        var user = new User();
        user.setId(switch (role) {
            case ADMIN -> 1L;
            case KOMISIJA -> 2L;
            case STUDENT -> 3L;
        });
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setKorisnickoIme(role.name());
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }
}
