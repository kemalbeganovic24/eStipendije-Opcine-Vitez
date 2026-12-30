package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.UserDao;
import org.example.model.Role;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import org.example.util.PasswordUtil;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class KorisnikServiceAdminTest {
    private static final String PASSWORD = "Ves162-Test-Password!";
    private Connection keeper;
    private MockedStatic<DatabaseConnection> defaultDatabase;
    private UserDao users;
    private KorisnikService service;

    @BeforeEach
    void setup() throws SQLException, IOException {
        // Administratorski upisi moraju ostati u testnoj bazi čak i ako servis zaobiđe zadanu konekciju.
        defaultDatabase = mockStatic(DatabaseConnection.class, call -> fail("Pristup podrazumijevanoj bazi."));
        String url = "jdbc:h2:mem:accounts_" + UUID.randomUUID() + ";MODE=MySQL";
        ConnectionProvider connections = () -> DriverManager.getConnection(url);
        keeper = connections.getConnection();
        try (var sql = new InputStreamReader(getClass().getResourceAsStream("admin-accounts.sql"),
                StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        users = new UserDao(connections);
        service = new KorisnikService(users, new AuditDao(connections), connections);
        login(1);
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (defaultDatabase != null) defaultDatabase.close();
        if (keeper != null) keeper.close();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "KOMISIJA"})
    void createsActiveStaffAccountWithHashedPasswordAndAuditsCreator(Role role) throws SQLException {
        createStaff(role);
        var account = users.findByUsername("nova.osoba").orElseThrow();
        var user = account.user();
        assertEquals(role, account.role());
        assertEquals("Šejla", user.getIme());
        assertEquals("Čolić", user.getPrezime());
        assertEquals("nova@example.invalid", user.getEmail());
        assertTrue(user.isAktivan());
        assertTrue(PasswordUtil.verify(PASSWORD, user.getLozinkaHash()));
        var listed = service.listUsers();
        assertEquals(5, listed.size());
        assertTrue(listed.stream().anyMatch(row -> row.user().getId().equals(user.getId()) && row.role() == role));
        assertTrue(listed.stream().allMatch(row -> row.user().getLozinkaHash() == null));
        assertAudit("INSERT", user.getId(), "Kreiran službeni račun");
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = Role.class, names = "STUDENT")
    void rejectsMissingOrNonStaffRole(Role role) throws SQLException {
        var before = accounts();
        var error = assertThrows(IllegalArgumentException.class, () -> createStaff(role));
        assertTrue(error.getMessage().contains("ulogu"));
        assertUnchanged(before);
    }

    @Test
    void cannotDeactivateOwnAccount() throws SQLException {
        var before = accounts();
        var error = assertThrows(IllegalArgumentException.class, () -> service.deactivate(1));
        assertTrue(error.getMessage().contains("vlastiti račun"));
        assertUnchanged(before);
    }

    @Test
    void deactivatesOnlySelectedAccountAndRejectsRepeatWithoutAnotherAudit() throws SQLException {
        service.deactivate(2);
        assertFalse(users.findById(keeper, 2).orElseThrow().user().isAktivan());
        assertTrue(users.findById(keeper, 1).orElseThrow().user().isAktivan());
        assertTrue(users.findById(keeper, 3).orElseThrow().user().isAktivan());
        assertThrows(IllegalArgumentException.class, () -> service.deactivate(2));
        assertAudit("STATUS_CHANGE", 2, "Deaktiviran korisnički račun");
    }

    @Test
    void resetReplacesPasswordAndClearsFailedAttemptsAndLock() throws SQLException {
        var before = users.findByUsername("student").orElseThrow().user();
        assertEquals(5, before.getNeuspjeliPokusaji());
        assertNotNull(before.getZakljucanDo());
        service.resetPassword(before.getId(), PASSWORD);
        var after = users.findByUsername("student").orElseThrow().user();
        assertEquals(before.getId(), after.getId());
        assertTrue(after.isAktivan());
        assertNotEquals(before.getLozinkaHash(), after.getLozinkaHash());
        assertTrue(PasswordUtil.verify(PASSWORD, after.getLozinkaHash()));
        assertEquals(0, after.getNeuspjeliPokusaji());
        assertNull(after.getZakljucanDo());
        assertAudit("UPDATE", 3, "Administratorski reset lozinke");
    }

    @ParameterizedTest
    @ValueSource(longs = {4, 999})
    void missingOrInactiveAccountsCannotBeResetOrDeactivated(long id) throws SQLException {
        var before = accounts();
        assertThrows(IllegalArgumentException.class, () -> service.deactivate(id));
        assertThrows(IllegalArgumentException.class, () -> service.resetPassword(id, PASSWORD));
        assertUnchanged(before);
    }

    @Test
    void invalidPasswordCannotCreateAnAccountOrUnlockAnExistingOne() throws SQLException {
        var before = accounts();
        assertThrows(IllegalArgumentException.class, () -> service.createStaff(
                "Ena", "Primjer", "nova.osoba", "nova@example.invalid", "kratka", Role.KOMISIJA));
        assertThrows(IllegalArgumentException.class, () -> service.resetPassword(3, "kratka"));
        assertThrows(IllegalArgumentException.class, () -> service.resetPassword(3, "ž".repeat(37)));
        assertUnchanged(before);
    }

    @ParameterizedTest
    @ValueSource(longs = {2, 3})
    void committeeAndStudentCannotManageAccounts(long id) throws SQLException {
        login(id);
        assertAccessDenied();
    }

    @Test
    void expiredSessionCannotManageAccounts() throws SQLException {
        Session.clear();
        assertAccessDenied();
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE korisnici SET aktivan = FALSE WHERE id = 1",
            "UPDATE korisnici SET uloga_id = 2 WHERE id = 1"})
    void rechecksAdminStatusEvenWhenSessionStillHasAdminRole(String change) throws SQLException {
        try (var sql = keeper.createStatement()) {
            assertEquals(1, sql.executeUpdate(change));
        }
        assertEquals(Role.ADMIN, Session.getCurrentUser().role());
        assertAccessDenied();
    }

    @Test
    void auditFailureRollsBackStaffCreation() throws SQLException {
        assertAuditFailureRollsBack(() -> createStaff(Role.KOMISIJA));
    }

    @Test
    void auditFailureRestoresActiveAccount() throws SQLException {
        assertAuditFailureRollsBack(() -> service.deactivate(2));
    }

    @Test
    void auditFailureRestoresPasswordFailedAttemptsAndLock() throws SQLException {
        assertAuditFailureRollsBack(() -> service.resetPassword(3, PASSWORD));
    }

    private void login(long id) throws SQLException {
        Session.setCurrentUser(users.findById(keeper, id).orElseThrow());
    }

    private void createStaff(Role role) throws SQLException {
        service.createStaff(" Šejla ", " Čolić ", " nova.osoba ", " nova@example.invalid ", PASSWORD, role);
    }

    private void assertAccessDenied() throws SQLException {
        var before = accounts();
        assertThrows(SecurityException.class, service::listUsers);
        assertThrows(SecurityException.class, () -> createStaff(Role.ADMIN));
        assertThrows(SecurityException.class, () -> service.deactivate(2));
        assertThrows(SecurityException.class, () -> service.resetPassword(3, PASSWORD));
        assertUnchanged(before);
    }

    private void assertAuditFailureRollsBack(Executable operation) throws SQLException {
        var before = accounts();
        try (var sql = keeper.createStatement()) {
            sql.execute("ALTER TABLE audit_log ADD CONSTRAINT odbij_upis CHECK (entitet <> 'korisnici')");
        }
        var error = assertThrows(SQLException.class, operation);
        assertEquals("23513", error.getSQLState());
        assertUnchanged(before);
    }

    private void assertAudit(String action, long targetId, String description) throws SQLException {
        try (var sql = keeper.createStatement(); var rows = sql.executeQuery("SELECT * FROM audit_log")) {
            assertTrue(rows.next());
            assertEquals(1, rows.getLong("korisnik_id"));
            assertEquals(action, rows.getString("akcija"));
            assertEquals("korisnici", rows.getString("entitet"));
            assertEquals(targetId, rows.getLong("entitet_id"));
            assertEquals(description, rows.getString("opis"));
            assertFalse(rows.next());
        }
    }

    private void assertUnchanged(List<Account> before) throws SQLException {
        assertEquals(before, accounts());
        try (var sql = keeper.createStatement(); var rows = sql.executeQuery("SELECT 1 FROM audit_log")) {
            assertFalse(rows.next());
        }
    }

    private record Account(long id, int role, boolean active, String hash, int attempts, LocalDateTime lockedUntil) {}

    private List<Account> accounts() throws SQLException {
        var result = new ArrayList<Account>();
        try (var sql = keeper.createStatement(); var rows = sql.executeQuery("SELECT * FROM korisnici ORDER BY id")) {
            while (rows.next()) {
                result.add(new Account(rows.getLong("id"), rows.getInt("uloga_id"), rows.getBoolean("aktivan"),
                        rows.getString("lozinka_hash"), rows.getInt("neuspjeli_pokusaji"),
                        rows.getObject("zakljucan_do", LocalDateTime.class)));
            }
        }
        return result;
    }
}
