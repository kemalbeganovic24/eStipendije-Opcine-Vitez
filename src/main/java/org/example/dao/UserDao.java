package org.example.dao;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.DatabaseConnection;
import org.example.util.ConnectionProvider;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserDao {


    private final ConnectionProvider connectionProvider;

    public UserDao() {
        this(DatabaseConnection::getConnection);
    }

    public UserDao(ConnectionProvider connectionProvider) {
        this.connectionProvider =
                java.util.Objects.requireNonNull(connectionProvider);
    }


    private static final String COLUMNS =
            "u.id, u.uloga_id, u.ime, u.prezime, u.korisnicko_ime, u.email, u.aktivan, r.sifra AS uloga_sifra";
    private static final String FROM = " FROM korisnici u JOIN uloge r ON r.id = u.uloga_id";

    public Optional<AuthUser> findByUsername(String username) throws SQLException {
        String sql = "SELECT " + COLUMNS + ", u.lozinka_hash, u.neuspjeli_pokusaji, u.zakljucan_do"
                + FROM + " WHERE u.korisnicko_ime = ?";
        try (Connection c = connectionProvider.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                AuthUser account = map(rs);
                account.user().setLozinkaHash(rs.getString("lozinka_hash"));
                account.user().setNeuspjeliPokusaji(rs.getInt("neuspjeli_pokusaji"));
                Timestamp lockedUntil = rs.getTimestamp("zakljucan_do");
                if (lockedUntil != null) {
                    account.user().setZakljucanDo(lockedUntil.toLocalDateTime());
                }
                return Optional.of(account);
            }
        }
    }

    public Optional<AuthUser> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT " + COLUMNS + FROM + " WHERE u.id = ?", this::map, id);
    }

    public boolean usernameOrEmailExists(Connection connection, String username, String email) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT id FROM korisnici WHERE korisnicko_ime = ? OR email = ? LIMIT 1",
                row -> row.getLong(1), username, email).isPresent();
    }


    public List<AuthUser> findAll(Connection connection) throws SQLException {
        String sql = "SELECT " + COLUMNS + FROM
                + " ORDER BY u.prezime, u.ime, u.korisnicko_ime";

        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {

            List<AuthUser> accounts = new ArrayList<>();

            while (rows.next()) {
                accounts.add(map(rows));
            }

            return accounts;
        }
    }


    /** Uloge puni db/schema.sql; ovdje se samo provjerava da postoje sve tri. */
    public boolean rolesExist() throws SQLException {
        String sql = "SELECT COUNT(*) FROM uloge";

        try (Connection connection = connectionProvider.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            return result.next()
                    && result.getLong(1) >= Role.values().length;
        }
    }

    public boolean adminExists() throws SQLException {
        String sql = "SELECT COUNT(*) FROM korisnici u "
                + "JOIN uloge r ON r.id = u.uloga_id "
                + "WHERE r.sifra = 'ADMIN'";

        try (Connection connection = connectionProvider.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            return result.next() && result.getLong(1) > 0;
        }
    }

    public long insert(String ime, String prezime, String korisnickoIme, String email,
                       String lozinkaHash, Role role) throws SQLException {
        try (Connection c = connectionProvider.getConnection()) {
            return insert(c, ime, prezime, korisnickoIme, email, lozinkaHash, role);
        }
    }

    public long insert(Connection c, String ime, String prezime, String korisnickoIme, String email,
                       String lozinkaHash, Role role) throws SQLException {
        String sql = "INSERT INTO korisnici (uloga_id, ime, prezime, korisnicko_ime, email, lozinka_hash) "
                + "VALUES ((SELECT id FROM uloge WHERE sifra = ?), ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, role.name());
            ps.setString(2, ime);
            ps.setString(3, prezime);
            ps.setString(4, korisnickoIme);
            ps.setString(5, email);
            ps.setString(6, lozinkaHash);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Baza nije vratila ID novog korisnika.");
                }
                return keys.getLong(1);
            }
        }
    }

    public Optional<String> lockActiveAccount(Connection c, long id, Role role) throws SQLException {
        String sql = "SELECT lozinka_hash FROM korisnici WHERE id = ? AND aktivan = TRUE "
                + "AND uloga_id = (SELECT id FROM uloge WHERE sifra = ?) FOR UPDATE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.setString(2, role.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty();
            }
        }
    }

    public boolean deactivate(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE korisnici SET aktivan = FALSE WHERE id = ? AND aktivan = TRUE")) {
            ps.setLong(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean updatePassword(Connection c, long id, String hash) throws SQLException {
        String sql = "UPDATE korisnici SET lozinka_hash = ?, neuspjeli_pokusaji = 0, zakljucan_do = NULL "
                + "WHERE id = ? AND aktivan = TRUE";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, hash);
            ps.setLong(2, id);
            return ps.executeUpdate() == 1;
        }
    }

    public void lockAdminRole(Connection c) throws SQLException {
        String sql = "SELECT id FROM uloge "
                + "WHERE sifra = 'ADMIN' FOR UPDATE";

        try (PreparedStatement statement = c.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            if (!result.next()) {
                throw new SQLException("Uloga ADMIN nedostaje.");
            }
        }
    }

    // ---- zaključavanje računa (vrijeme je u UTC, računa ga baza) ----

    public boolean isLocked(long id) throws SQLException {
        try (Connection c = connectionProvider.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT zakljucan_do IS NOT NULL AND zakljucan_do > UTC_TIMESTAMP(6) "
                             + "FROM korisnici WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    /** Bilježi neuspjeli pokušaj; nakon maxAttempts zaključava račun na lockMinutes minuta. */
    public void registerFailedLogin(long id, String hash, int maxAttempts, int lockMinutes) throws SQLException {
        try (Connection c = connectionProvider.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE korisnici SET neuspjeli_pokusaji = IF(zakljucan_do IS NULL, neuspjeli_pokusaji + 1, 1), "
                             + "zakljucan_do = CASE WHEN neuspjeli_pokusaji >= ? "
                             + "THEN DATE_ADD(UTC_TIMESTAMP(6), INTERVAL ? MINUTE) ELSE NULL END "
                             + "WHERE id = ? AND aktivan = TRUE AND CAST(lozinka_hash AS BINARY) = ? "
                             + "AND (zakljucan_do IS NULL OR zakljucan_do <= UTC_TIMESTAMP(6))")) {
            ps.setInt(1, maxAttempts);
            ps.setInt(2, lockMinutes);
            ps.setLong(3, id);
            ps.setString(4, hash);
            ps.executeUpdate();
        }
    }

    public boolean registerSuccessfulLogin(long id, String hash) throws SQLException {
        try (Connection c = connectionProvider.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE korisnici SET neuspjeli_pokusaji = 0, zakljucan_do = NULL, "
                             + "zadnja_prijava_at = UTC_TIMESTAMP(6) WHERE id = ? AND aktivan = TRUE "
                             + "AND CAST(lozinka_hash AS BINARY) = ? "
                             + "AND (zakljucan_do IS NULL OR zakljucan_do <= UTC_TIMESTAMP(6))")) {
            ps.setLong(1, id);
            ps.setString(2, hash);
            return ps.executeUpdate() == 1;
        }
    }

    private AuthUser map(ResultSet rs) throws SQLException {
        User user = new User(
                rs.getInt("uloga_id"),
                rs.getString("ime"),
                rs.getString("prezime"),
                rs.getString("korisnicko_ime"),
                rs.getString("email"),
                null,
                rs.getBoolean("aktivan"));
        user.setId(rs.getLong("id"));
        return new AuthUser(user, Role.fromSifra(rs.getString("uloga_sifra")));
    }
}
