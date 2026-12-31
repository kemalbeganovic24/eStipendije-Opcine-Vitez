
package org.example.service;
import org.example.dao.UserDao;
import org.example.util.ConnectionProvider;
import org.example.dao.AuditDao;
import org.example.model.AuthUser;
import org.example.util.PasswordUtil;
import org.example.service.AccountLockedException;
import org.junit.jupiter.api.BeforeEach;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;


import java.util.Optional;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
@EnabledIfEnvironmentVariable(named = "VES33_DB_PORT", matches = "[0-9]+")
class Ves33DatabaseIntegrationTest {


    private ConnectionProvider localTestProvider() throws Exception {

        assertEquals("127.0.0.1", System.getenv("VES33_DB_HOST"));
        int port = Integer.parseInt(System.getenv("VES33_DB_PORT"));
        assertTrue(port > 0 && port <= 65535);
        assertEquals("estipendija_ves33", System.getenv("VES33_DB_NAME"));
        assertEquals("ves33_tester", System.getenv("VES33_DB_USERNAME"));

        String password = System.getenv("VES33_DB_PASSWORD");
        assertNotNull(password);
        assertFalse(password.isBlank());

        String url = "jdbc:mysql://127.0.0.1:" + port + "/estipendija_ves33";

        Properties properties = new Properties();
        properties.setProperty("user", "ves33_tester");
        properties.setProperty("password", password);
        properties.setProperty("connectTimeout", "10000");
        properties.setProperty("connectionTimeZone", "UTC");
        properties.setProperty("forceConnectionTimeZoneToSession", "true");

        ConnectionProvider provider =
                () -> DriverManager.getConnection(url, properties);

        // Provjera stvarne baze prije korištenja konekcije.
        try (Connection connection = provider.getConnection()) {
            assertEquals("estipendija_ves33", connection.getCatalog());

            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 "SELECT DATABASE(), CURRENT_USER()")) {

                try (ResultSet result = statement.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals("estipendija_ves33", result.getString(1));
                    assertTrue(result.getString(2).startsWith("ves33_tester@"));
                }
            }
        }

        return provider;
    }




    @Test
    void konekcijaNaLokalnuTestnuBazuRadi() throws Exception {

        ConnectionProvider provider = localTestProvider();

        try (Connection connection = provider.getConnection()) {
            assertFalse(connection.isClosed());
            assertEquals("estipendija_ves33", connection.getCatalog());

            String sql = "SELECT COUNT(*) FROM korisnici "
                    + "WHERE korisnicko_ime = ?";

            try (PreparedStatement statement =
                         connection.prepareStatement(sql)) {

                statement.setString(1, "ves33.test");

                try (ResultSet result = statement.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals(1, result.getInt(1));
                }
            }
        }
    }




    @Test
    void userDaoKoristiLokalnuTestnuBazu() throws Exception {

        ConnectionProvider provider = localTestProvider();

        UserDao userDao = new UserDao(provider);

        var korisnik = userDao.findByUsername("ves33.test");

        assertTrue(korisnik.isPresent());
        assertEquals("ves33.test",
                korisnik.orElseThrow().user().getKorisnickoIme());
    }



    @Test
    void auditPovezujePogresnuPrijavuUspjehIOdjavuSIstimKorisnikom() throws Exception {
        var provider = localTestProvider();
        var users = new UserDao(provider);
        var auth = new AuthService(users, new AuditDao(provider));
        long id = users.findByUsername("ves33.test").orElseThrow().user().getId();
        try (var connection = provider.getConnection();
             var statement = connection.createStatement()) {
            long last;
            try (var rows = statement.executeQuery("SELECT COALESCE(MAX(id),0) FROM audit_log")) {
                assertTrue(rows.next());
                last = rows.getLong(1);
            }
            assertTrue(auth.login("ves33.test", "Test-pogrešna").isEmpty());
            var account = auth.login("ves33.test", "Test123!Demo").orElseThrow();
            auth.logout(account);
            try (var query = connection.prepareStatement("""
                    SELECT akcija, entitet, entitet_id, vrijeme_akcije, opis
                    FROM audit_log WHERE id > ? AND korisnik_id = ?
                    AND akcija IN ('LOGIN_FAILED','LOGIN','LOGOUT') ORDER BY id
                    """)) {
                query.setLong(1, last);
                query.setLong(2, id);
                try (var rows = query.executeQuery()) {
                    for (String action : List.of("LOGIN_FAILED", "LOGIN", "LOGOUT")) {
                        assertTrue(rows.next());
                        assertEquals(action, rows.getString("akcija"));
                        assertEquals("korisnici", rows.getString("entitet"));
                        assertEquals(id, rows.getLong("entitet_id"));
                        assertNotNull(rows.getTimestamp("vrijeme_akcije"));
                        assertFalse(rows.getString("opis").contains("Test-pogrešna"));
                        assertFalse(rows.getString("opis").contains("Test123!Demo"));
                    }
                    assertFalse(rows.next());
                }
            }
        }
    }

    @Test
    void stvarnaPrijavaKoristiLokalnuBazu() throws Exception {
        ConnectionProvider provider = localTestProvider();

        UserDao userDao = new UserDao(provider);
        AuditDao auditDao = new AuditDao(provider);
        AuthService authService = new AuthService(userDao, auditDao);

        Optional<AuthUser> rezultat =
                authService.login("ves33.test", "Test123!Demo");

        assertTrue(rezultat.isPresent());
        assertEquals("ves33.test",
                rezultat.orElseThrow().user().getKorisnickoIme());

        assertFalse(userDao.isLocked(
                rezultat.orElseThrow().user().getId()
        ));

        try (Connection connection = provider.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT neuspjeli_pokusaji FROM korisnici "
                             + "WHERE korisnicko_ime = ?")) {

            statement.setString(1, "ves33.test");

            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                assertEquals(0, result.getInt(1));
            }
        }
    }






    @Test
    void racunSeZakljucavaNakonPetPogresnihLozinki()
            throws Exception {

        ConnectionProvider provider = localTestProvider();

        UserDao userDao = new UserDao(provider);
        AuditDao auditDao = new AuditDao(provider);
        AuthService authService = new AuthService(userDao, auditDao);

        long id = userDao.findByUsername("ves33.test")
                .orElseThrow().user().getId();

        // @BeforeEach je već resetovao testnog korisnika.

        for (int pokusaj = 1; pokusaj <= 5; pokusaj++) {
            Optional<AuthUser> rezultat =
                    authService.login("ves33.test", "PogresnaLozinka");

            assertTrue(rezultat.isEmpty());
            assertEquals(pokusaj == 5, userDao.isLocked(id));
        }

        // Ispravna lozinka ne smije omogućiti prijavu dok je račun zaključan.
        assertThrows(
                AccountLockedException.class,
                () -> authService.login("ves33.test", "Test123!Demo")
        );
    }





    @BeforeEach
    void resetTestnogKorisnika() throws Exception {

        ConnectionProvider provider = localTestProvider();

        try (Connection connection = provider.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE korisnici "
                             + "SET neuspjeli_pokusaji = 0, "
                             + "zakljucan_do = NULL "
                             + "WHERE korisnicko_ime = ?")) {

            statement.setString(1, "ves33.test");
            assertEquals(1, statement.executeUpdate());
        }
    }







    @Test
    void racunSeOtkljucavaNakonIstekaBlokade() throws Exception {

        ConnectionProvider provider = localTestProvider();

        UserDao userDao = new UserDao(provider);
        AuditDao auditDao = new AuditDao(provider);
        AuthService authService = new AuthService(userDao, auditDao);

        long id = userDao.findByUsername("ves33.test")
                .orElseThrow().user().getId();

        // Simuliramo da je blokada istekla.
        try (Connection connection = provider.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE korisnici SET neuspjeli_pokusaji = 5, "
                             + "zakljucan_do = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND "
                             + "WHERE id = ?")) {

            statement.setLong(1, id);
            assertEquals(1, statement.executeUpdate());
        }

        assertFalse(userDao.isLocked(id));

        // Nakon isteka, nova pogrešna lozinka počinje brojanje od 1.
        assertTrue(
                authService.login("ves33.test", "PogresnaLozinka")
                        .isEmpty()
        );

        try (Connection connection = provider.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT neuspjeli_pokusaji, zakljucan_do "
                             + "FROM korisnici WHERE id = ?")) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                assertEquals(1, result.getInt("neuspjeli_pokusaji"));
                assertNull(result.getTimestamp("zakljucan_do"));
            }
        }

        // Ispravna lozinka ponovo omogućava prijavu.
        assertTrue(
                authService.login("ves33.test", "Test123!Demo")
                        .isPresent()
        );

        var korisnik = userDao.findByUsername("ves33.test")
                .orElseThrow();

        assertEquals(0, korisnik.user().getNeuspjeliPokusaji());
        assertFalse(userDao.isLocked(id));
    }









    @Test
    void paralelniPogresniPokusajiZakljucavajuRacun() throws Exception {

        ConnectionProvider provider = localTestProvider();

        UserDao userDao = new UserDao(provider);
        AuditDao auditDao = new AuditDao(provider);
        AuthService authService = new AuthService(userDao, auditDao);

        long id = userDao.findByUsername("ves33.test")
                .orElseThrow().user().getId();

        int brojPokusaja = 5;

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor =
                Executors.newFixedThreadPool(brojPokusaja);

        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();

            for (int i = 0; i < brojPokusaja; i++) {
                tasks.add(() -> {
                    start.await();

                    try {
                        return authService.login(
                                "ves33.test",
                                "PogresnaLozinka"
                        ).isEmpty();
                    } catch (AccountLockedException exception) {
                        return true;
                    }
                });
            }

            List<Future<Boolean>> futures = new ArrayList<>();

            for (Callable<Boolean> task : tasks) {
                futures.add(executor.submit(task));
            }

            start.countDown();

            for (Future<Boolean> future : futures) {
                assertTrue(future.get(30, TimeUnit.SECONDS));
            }

            assertTrue(userDao.isLocked(id));

            try (Connection connection = provider.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT neuspjeli_pokusaji, zakljucan_do "
                                 + "FROM korisnici WHERE id = ?")) {

                statement.setLong(1, id);

                try (ResultSet result = statement.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals(5, result.getInt("neuspjeli_pokusaji"));
                    assertNotNull(result.getTimestamp("zakljucan_do"));
                }
            }

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }


}
