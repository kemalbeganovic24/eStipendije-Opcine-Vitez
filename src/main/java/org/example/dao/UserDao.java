package org.example.dao;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.Optional;

public class UserDao {

    private static final String SELECT =
            "SELECT u.id, u.uloga_id, u.ime, u.prezime, u.korisnicko_ime, u.email, u.lozinka_hash, "
                    + "u.aktivan, u.neuspjeli_pokusaji, u.zakljucan_do, r.sifra AS uloga_sifra "
                    + "FROM korisnici u JOIN uloge r ON r.id = u.uloga_id";

    public Optional<AuthUser> findByUsername(String username) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT + " WHERE u.korisnicko_ime = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Uloge puni db/schema.sql; ovdje se samo provjerava da postoje sve tri. */
    public boolean rolesExist() throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM uloge")) {
            rs.next();
            return rs.getLong(1) >= Role.values().length;
        }
    }

    public boolean adminExists() throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT COUNT(*) FROM korisnici u JOIN uloge r ON r.id = u.uloga_id "
                             + "WHERE r.sifra = 'ADMIN'")) {
            rs.next();
            return rs.getLong(1) > 0;
        }
    }

    public long insert(String ime, String prezime, String korisnickoIme, String email,
                       String lozinkaHash, Role role) throws SQLException {
        String sql = "INSERT INTO korisnici (uloga_id, ime, prezime, korisnicko_ime, email, lozinka_hash) "
                + "VALUES ((SELECT id FROM uloge WHERE sifra = ?), ?, ?, ?, ?, ?)";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, role.name());
            ps.setString(2, ime);
            ps.setString(3, prezime);
            ps.setString(4, korisnickoIme);
            ps.setString(5, email);
            ps.setString(6, lozinkaHash);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    // ---- zaključavanje računa (vrijeme je u UTC, računa ga baza) ----

    /** Je li račun trenutno zaključan (zakljucan_do u budućnosti)? */
    public boolean isLocked(long id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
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
    public void registerFailedLogin(long id, int maxAttempts, int lockMinutes) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE korisnici SET neuspjeli_pokusaji = neuspjeli_pokusaji + 1, "
                             + "zakljucan_do = CASE WHEN neuspjeli_pokusaji + 1 >= ? "
                             + "THEN DATE_ADD(UTC_TIMESTAMP(6), INTERVAL ? MINUTE) ELSE zakljucan_do END "
                             + "WHERE id = ?")) {
            ps.setInt(1, maxAttempts);
            ps.setInt(2, lockMinutes);
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    public void registerSuccessfulLogin(long id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE korisnici SET neuspjeli_pokusaji = 0, zakljucan_do = NULL, "
                             + "zadnja_prijava_at = UTC_TIMESTAMP(6) WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    private AuthUser map(ResultSet rs) throws SQLException {
        User user = new User(
                rs.getInt("uloga_id"),
                rs.getString("ime"),
                rs.getString("prezime"),
                rs.getString("korisnicko_ime"),
                rs.getString("email"),
                rs.getString("lozinka_hash"),
                rs.getBoolean("aktivan"));
        user.setId(rs.getLong("id"));
        user.setNeuspjeliPokusaji(rs.getInt("neuspjeli_pokusaji"));
        Timestamp lockedUntil = rs.getTimestamp("zakljucan_do");
        if (lockedUntil != null) {
            user.setZakljucanDo(lockedUntil.toLocalDateTime());
        }
        return new AuthUser(user, Role.fromSifra(rs.getString("uloga_sifra")));
    }
}
