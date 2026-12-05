package org.example.service;

import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.CiklusStudija;
import org.example.model.Role;
import org.example.model.Student;
import org.example.model.VrstaRacuna;
import org.example.util.DatabaseConfig;
import org.example.util.DatabaseConnection;
import org.example.util.PasswordUtil;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
@EnabledIfSystemProperty(named = "estipendija.test.accounts", matches = "true")
class AccountsIntegrationTest {

    private static final String DEMO_PASSWORD = "Test123!Demo";
    private static final String ORIGINAL_PASSWORD = "Test-Account-02";
    private static final String NEW_PASSWORD = "Test-Reset-02";
    private final KorisnikService accounts = new KorisnikService();
    private final StudentService students = new StudentService();
    private final AuthService auth = new AuthService();
    private final UserDao users = new UserDao();

    @BeforeAll
    static void requireLocalFixture() {
        assertEquals("127.0.0.1", DatabaseConfig.getHost(), "Test zahtijeva lokalnu bazu s demo podacima.");
    }

    @AfterEach
    void clearSession() {
        Session.clear();
    }

    @Test
    void adminCreatesBothStaffRolesResetsLockAndDeactivatesAccount() throws Exception {
        AuthUser admin = login("demo.admin", DEMO_PASSWORD);
        assertThrows(IllegalArgumentException.class, () -> accounts.deactivate(admin.user().getId()));
        assertThrows(IllegalArgumentException.class, () -> accounts.createStaff(
                "Demo", "Student", "test.02.wrongrole", "wrongrole@example.invalid", ORIGINAL_PASSWORD, Role.STUDENT));
        accounts.createStaff("Demo", "Komisija", "test.02.komisija", "test.02.komisija@example.invalid",
                ORIGINAL_PASSWORD, Role.KOMISIJA);
        accounts.createStaff("Demo", "Admin", "test.02.admin", "test.02.admin@example.invalid",
                ORIGINAL_PASSWORD, Role.ADMIN);

        AuthUser committee = auth.login("test.02.komisija", ORIGINAL_PASSWORD).orElseThrow();
        assertEquals(Role.KOMISIJA, committee.role());
        assertEquals(Role.ADMIN, auth.login("test.02.admin", ORIGINAL_PASSWORD).orElseThrow().role());
        long id = committee.user().getId();
        assertTrue(accounts.listUsers().stream().allMatch(row -> row.user().getLozinkaHash() == null));
        assertThrows(IllegalArgumentException.class, () -> accounts.createStaff(
                "Demo", "Drugi", "test.02.duplicate", "test.02.komisija@example.invalid", ORIGINAL_PASSWORD, Role.ADMIN));

        for (int attempt = 1; attempt <= AuthService.MAX_ATTEMPTS; attempt++) {
            assertTrue(auth.login("test.02.komisija", "Netačna-lozinka").isEmpty());
            assertEquals(attempt == AuthService.MAX_ATTEMPTS, users.isLocked(id));
        }
        assertThrows(AccountLockedException.class, () -> auth.login("test.02.komisija", ORIGINAL_PASSWORD));

        accounts.resetPassword(id, NEW_PASSWORD);
        assertFalse(users.isLocked(id));
        assertEquals(0, users.findByUsername("test.02.komisija").orElseThrow().user().getNeuspjeliPokusaji());
        assertTrue(auth.login("test.02.komisija", ORIGINAL_PASSWORD).isEmpty());
        assertTrue(auth.login("test.02.komisija", NEW_PASSWORD).isPresent());
        accounts.deactivate(id);
        assertTrue(auth.login("test.02.komisija", NEW_PASSWORD).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> accounts.resetPassword(id, ORIGINAL_PASSWORD));
        assertEquals("STATUS_CHANGE", lastAuditAction(id));
        Session.setCurrentUser(committee);
        assertThrows(SecurityException.class, () -> accounts.changeOwnPassword(NEW_PASSWORD, ORIGINAL_PASSWORD));
    }

    @Test
    void registrationIsAtomicAndRejectsDuplicateJmbgUsernameAndEmail() throws Exception {
        Student input = studentFixture();
        students.register("Demo", "Student", "test.02.student", "test.02.student@example.invalid",
                ORIGINAL_PASSWORD, input);
        AuthUser student = login("test.02.student", ORIGINAL_PASSWORD);
        assertEquals(Role.STUDENT, student.role());
        assertNotEquals(ORIGINAL_PASSWORD, student.user().getLozinkaHash());
        assertTrue(PasswordUtil.verify(ORIGINAL_PASSWORD, student.user().getLozinkaHash()));
        assertEquals(input.getJmbg(), students.loadOwnProfile().getJmbg());

        assertThrows(IllegalArgumentException.class, () -> students.register(
                "Demo", "Duplikat", "test.02.failed-jmbg", "failed-jmbg@example.invalid", ORIGINAL_PASSWORD, input));
        assertTrue(users.findByUsername("test.02.failed-jmbg").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> students.register(
                "Demo", "Duplikat", "TEST.02.STUDENT", "failed-user@example.invalid", ORIGINAL_PASSWORD, input));
        assertThrows(IllegalArgumentException.class, () -> students.register(
                "Demo", "Duplikat", "test.02.failed-email", "TEST.02.STUDENT@example.invalid", ORIGINAL_PASSWORD, input));
        assertTrue(users.findByUsername("test.02.failed-email").isEmpty());
    }

    @Test
    void studentEditsOnlyOwnProfileAndExistingDemoProfileCanBeSaved() throws Exception {
        AuthUser lejla = login("demo.lejla", DEMO_PASSWORD);
        Student original = students.loadOwnProfile();
        login("demo.amar", DEMO_PASSWORD);
        Student change = students.loadOwnProfile();
        String jmbg = change.getJmbg();
        LocalDate birthDate = change.getDatumRodjenja();
        change.setKorisnikId(lejla.user().getId());
        change.setId(original.getId());
        change.setJmbg("0102000990008");
        change.setDatumRodjenja(LocalDate.of(2000, 2, 1));
        change.setCiklusStudija(CiklusStudija.II);
        change.setGodinaStudija(3);
        change.setProsjekOcjena(new BigDecimal("8.25"));
        change.setBrojRacuna("BA39 1234 5678 9012 3428");
        change.setVrstaRacuna(VrstaRacuna.IBAN);

        Student saved = students.updateOwnProfile(change);
        assertEquals(jmbg, saved.getJmbg());
        assertEquals(birthDate, saved.getDatumRodjenja());
        assertEquals(new BigDecimal("8.25"), saved.getProsjekOcjena());
        assertEquals("BA391234567890123428", saved.getBrojRacuna());
        change.setProsjekOcjena(new BigDecimal("11"));
        assertThrows(IllegalArgumentException.class, () -> students.updateOwnProfile(change));
        assertEquals(saved.getProsjekOcjena(), students.loadOwnProfile().getProsjekOcjena());

        Session.setCurrentUser(lejla);
        Student legacy = students.loadOwnProfile();
        assertEquals(original.getProsjekOcjena(), legacy.getProsjekOcjena());
        legacy.setTelefon("060-000-0011");
        Student updated = students.updateOwnProfile(legacy);
        assertEquals("060-000-0011", updated.getTelefon());
        assertEquals(original.getBrojRacuna(), updated.getBrojRacuna());
        assertEquals(original.getJmbg(), updated.getJmbg());
    }

    @Test
    void nonAdminsCannotManageAccountsAndStaffCanChangeOwnPassword() throws Exception {
        login("demo.komisija2", DEMO_PASSWORD);
        assertThrows(SecurityException.class, accounts::listUsers);
        assertThrows(SecurityException.class, () -> accounts.resetPassword(1, NEW_PASSWORD));
        assertThrows(SecurityException.class, () -> accounts.deactivate(1));
        assertThrows(SecurityException.class, () -> accounts.createStaff(
                "Demo", "Admin", "blocked", "blocked@example.invalid", ORIGINAL_PASSWORD, Role.ADMIN));
        assertThrows(SecurityException.class, students::loadOwnProfile);
        assertThrows(IllegalArgumentException.class, () -> accounts.changeOwnPassword(NEW_PASSWORD, ORIGINAL_PASSWORD));
        accounts.changeOwnPassword(DEMO_PASSWORD, NEW_PASSWORD);
        try {
            assertTrue(auth.login("demo.komisija2", DEMO_PASSWORD).isEmpty());
            assertTrue(auth.login("demo.komisija2", NEW_PASSWORD).isPresent());
        } finally {
            accounts.changeOwnPassword(NEW_PASSWORD, DEMO_PASSWORD);
        }
    }

    private AuthUser login(String username, String password) throws Exception {
        AuthUser account = auth.login(username, password).orElseThrow();
        Session.setCurrentUser(account);
        return account;
    }

    private Student studentFixture() {
        Student input = new Student(null, LocalDate.of(2000, 2, 1), "Testna ulica 2", "Vitez", "Vitez");
        input.setJmbg("0102000990008");
        return input;
    }

    private String lastAuditAction(long targetId) throws Exception {
        String query = "SELECT akcija FROM audit_log WHERE entitet = 'korisnici' AND entitet_id = ? "
                + "AND akcija IN ('INSERT', 'UPDATE', 'STATUS_CHANGE') ORDER BY id DESC LIMIT 1";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setLong(1, targetId);
            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                return result.getString(1);
            }
        }
    }
}
