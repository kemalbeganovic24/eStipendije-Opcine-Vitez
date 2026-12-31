
package org.example.service;

import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.util.ConnectionProvider;
import org.example.util.Session;

import org.junit.jupiter.api.AfterEach;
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
class Ves30DatabaseIntegrationTest {

    private static final String TEST_USERNAME = "ves30.test";
    private static final long TEST_USER_ID = 2L;

    private ConnectionProvider localTestProvider() throws Exception {

        assertEquals("127.0.0.1",
                System.getenv("VES33_DB_HOST"));
        int port = Integer.parseInt(System.getenv("VES33_DB_PORT"));
        assertTrue(port > 0 && port <= 65535);
        assertEquals("estipendija_ves33",
                System.getenv("VES33_DB_NAME"));
        assertEquals("ves33_tester",
                System.getenv("VES33_DB_USERNAME"));

        String password = System.getenv("VES33_DB_PASSWORD");

        assertNotNull(password);
        assertFalse(password.isBlank());

        Properties properties = new Properties();
        properties.setProperty("user", "ves33_tester");
        properties.setProperty("password", password);
        properties.setProperty("connectTimeout", "10000");
        properties.setProperty("connectionTimeZone", "UTC");
        properties.setProperty(
                "forceConnectionTimeZoneToSession", "true"
        );

        String url =
                "jdbc:mysql://127.0.0.1:" + port + "/estipendija_ves33";

        ConnectionProvider provider =
                () -> DriverManager.getConnection(url, properties);

        try (Connection connection = provider.getConnection()) {

            assertEquals(
                    "estipendija_ves33",
                    connection.getCatalog()
            );

            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 "SELECT DATABASE(), CURRENT_USER()"
                         );
                 ResultSet result = statement.executeQuery()) {

                assertTrue(result.next());

                assertEquals(
                        "estipendija_ves33",
                        result.getString(1)
                );

                assertTrue(
                        result.getString(2)
                                .startsWith("ves33_tester@")
                );
            }
        }

        return provider;
    }

    @AfterEach
    void cleanup() {
        Session.clear();
    }

    @Test
    void aktivanKorisnikZadrzavaSesiju() throws Exception {

        ConnectionProvider provider = localTestProvider();

        UserDao userDao = new UserDao(provider);
        SessionService sessionService =
                new SessionService(userDao, provider);

        AuthUser auth;

        try (Connection connection = provider.getConnection()) {

            auth = userDao.findById(
                    connection, TEST_USER_ID
            ).orElseThrow();
        }

        assertEquals(
                TEST_USERNAME,
                auth.user().getKorisnickoIme()
        );

        assertTrue(auth.user().isAktivan());
        assertEquals(Role.ADMIN, auth.role());

        // Ne mijenjamo podatke u MySQL bazi.
        Session.setCurrentUser(auth);

        SessionUser expected = Session.getCurrentUser();

        SessionUser validated =
                sessionService.requireValidSession();

        assertSame(expected, validated);
        assertTrue(Session.isCurrent(expected));
        assertEquals(TEST_USER_ID, validated.id());
        assertEquals(Role.ADMIN, validated.role());
    }

    @Test
    void deaktiviranKorisnikGubiSesiju() throws Exception {
        ConnectionProvider provider = localTestProvider();
        UserDao userDao = new UserDao(provider);
        SessionService sessionService =
                new SessionService(userDao, provider);

        try {
            AuthUser auth;

            try (Connection connection = provider.getConnection()) {
                auth = userDao.findById(
                        connection, TEST_USER_ID
                ).orElseThrow();
            }

            assertEquals(TEST_USERNAME,
                    auth.user().getKorisnickoIme());
            assertEquals(Role.ADMIN, auth.role());
            assertTrue(auth.user().isAktivan());

            Session.setCurrentUser(auth);
            SessionUser expected = Session.getCurrentUser();

            try (Connection connection = provider.getConnection();
                 PreparedStatement statement =
                         connection.prepareStatement(
                                 "UPDATE korisnici SET aktivan = FALSE "
                                         + "WHERE id = ? AND korisnicko_ime = ?"
                         )) {

                statement.setLong(1, TEST_USER_ID);
                statement.setString(2, TEST_USERNAME);
                assertEquals(1, statement.executeUpdate());
            }

            assertThrows(SecurityException.class,
                    sessionService::requireValidSession);

            assertFalse(Session.isCurrent(expected));
            assertNull(Session.getCurrentUser());

        } finally {
            // Vraćamo isključivo korisnika ves30.test.
            try (Connection connection = provider.getConnection();
                 PreparedStatement statement =
                         connection.prepareStatement(
                                 "UPDATE korisnici SET aktivan = TRUE "
                                         + "WHERE id = ? AND korisnicko_ime = ?"
                         )) {

                statement.setLong(1, TEST_USER_ID);
                statement.setString(2, TEST_USERNAME);
                assertEquals(1, statement.executeUpdate());
            }

            Session.clear();
        }
    }

    @Test
    void promjenaUlogePonistavaPostojecuSesiju() throws Exception {
        ConnectionProvider provider = localTestProvider();
        UserDao userDao = new UserDao(provider);
        SessionService sessionService =
                new SessionService(userDao, provider);

        try {
            AuthUser auth;

            try (Connection connection = provider.getConnection()) {
                auth = userDao.findById(
                        connection, TEST_USER_ID
                ).orElseThrow();
            }

            assertEquals(TEST_USERNAME,
                    auth.user().getKorisnickoIme());
            assertTrue(auth.user().isAktivan());
            assertEquals(Role.ADMIN, auth.role());

            Session.setCurrentUser(auth);
            SessionUser previous = Session.getCurrentUser();

            // Promjena uloge isključivo za ves30.test.
            try (Connection connection = provider.getConnection();
                 PreparedStatement statement =
                         connection.prepareStatement(
                                 "UPDATE korisnici "
                                         + "SET uloga_id = "
                                         + "(SELECT id FROM uloge WHERE sifra = ?) "
                                         + "WHERE id = ? AND korisnicko_ime = ?"
                         )) {

                statement.setString(1, "STUDENT");
                statement.setLong(2, TEST_USER_ID);
                statement.setString(3, TEST_USERNAME);

                assertEquals(1, statement.executeUpdate());
            }

            // Stara sesija više ne smije biti važeća.
            assertThrows(SecurityException.class,
                    sessionService::requireValidSession);

            assertFalse(Session.isCurrent(previous));
            assertNull(Session.getCurrentUser());

        } finally {
            // Vraćanje uloge ADMIN samo korisniku ves30.test.
            try (Connection connection = provider.getConnection();
                 PreparedStatement statement =
                         connection.prepareStatement(
                                 "UPDATE korisnici "
                                         + "SET uloga_id = "
                                         + "(SELECT id FROM uloge WHERE sifra = ?) "
                                         + "WHERE id = ? AND korisnicko_ime = ?"
                         )) {

                statement.setString(1, "ADMIN");
                statement.setLong(2, TEST_USER_ID);
                statement.setString(3, TEST_USERNAME);

                assertEquals(1, statement.executeUpdate());
            }

            Session.clear();
        }
    }



}
