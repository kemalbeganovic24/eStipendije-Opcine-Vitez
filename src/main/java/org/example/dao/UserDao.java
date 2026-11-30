package ba.vitez.estipendija.dao;

import ba.vitez.estipendija.model.Role;
import ba.vitez.estipendija.model.User;
import ba.vitez.estipendija.util.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Pristup tabelama korisnici i uloge. Ime, prezime i email su samo ovdje;
 * podaci studenta su u tabeli kandidati (CandidateDao).
 */
public class UserDao {

    private static final String SELECT =
            "SELECT u.id, u.ime, u.prezime, u.korisnicko_ime, u.lozinka_hash, u.email, "
                    + "r.sifra AS uloga, u.aktivan, u.neuspjeli_pokusaji, u.zakljucan_do "
                    + "FROM korisnici u JOIN uloge r ON r.id = u.uloga_id";

    public Optional<User> findByUsername(String username) throws SQLException {
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement(SELECT + " WHERE u.korisnicko_ime = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(map(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<User> findAll() throws SQLException {
        List<User> users = new ArrayList<>();
        try (Connection c = Database.get().getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(SELECT + " ORDER BY u.korisnicko_ime")) {
            while (rs.next()) {
                users.add(map(rs));
            }
        }
        return users;
    }

    public long count() throws SQLException {
        try (Connection c = Database.get().getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM korisnici")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /** Uloge puni schema.sql (ADMIN, KOMISIJA, STUDENT); ovdje se samo provjerava da postoje. */
    public boolean rolesExist() throws SQLException {
        try (Connection c = Database.get().getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM uloge")) {
            rs.next();
            return rs.getLong(1) >= Role.values().length;
        }
    }

    public long insert(User user) throws SQLException {
        String[] names = splitName(user.fullName());
        String sql = "INSERT INTO korisnici (ime, prezime, korisnicko_ime, email, lozinka_hash, uloga_id, aktivan) "
                + "VALUES (?, ?, ?, ?, ?, (SELECT id FROM uloge WHERE sifra = ?), ?)";
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, names[0]);
            ps.setString(2, names[1]);
            ps.setString(3, user.username());
            ps.setString(4, user.email());
            ps.setString(5, user.passwordHash());
            ps.setString(6, user.role().name());
            ps.setBoolean(7, user.enabled());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public void setEnabled(long id, boolean enabled) throws SQLException {
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE korisnici SET aktivan = ? WHERE id = ?")) {
            ps.setBoolean(1, enabled);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    /** Nova lozinka odmah skida zakljucavanje i brise neuspjele pokusaje. */
    public void updatePassword(long id, String passwordHash) throws SQLException {
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE korisnici SET lozinka_hash = ?, neuspjeli_pokusaji = 0, zakljucan_do = NULL "
                             + "WHERE id = ?")) {
            ps.setString(1, passwordHash);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    // ---- zakljucavanje racuna (vrijeme je u UTC, racuna ga baza) ----

    /** Je li racun trenutno zakljucan (zakljucan_do u buducnosti)? */
    public boolean isLocked(long id) throws SQLException {
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT zakljucan_do IS NOT NULL AND zakljucan_do > UTC_TIMESTAMP(6) "
                             + "FROM korisnici WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    /** Biljezi neuspjeli pokusaj; nakon maxAttempts zakljucava racun na lockMinutes minuta. */
    public void registerFailedLogin(long id, int maxAttempts, int lockMinutes) throws SQLException {
        try (Connection c = Database.get().getConnection();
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
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE korisnici SET neuspjeli_pokusaji = 0, zakljucan_do = NULL, "
                             + "zadnja_prijava_at = UTC_TIMESTAMP(6) WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    private static String[] splitName(String fullName) {
        String trimmed = fullName == null ? "" : fullName.trim();
        int space = trimmed.indexOf(' ');
        if (space < 0) {
            return new String[]{trimmed, "-"};
        }
        return new String[]{trimmed.substring(0, space), trimmed.substring(space + 1).trim()};
    }

    private User map(ResultSet rs) throws SQLException {
        String first = rs.getString("ime");
        String last = rs.getString("prezime");
        String fullName = "-".equals(last) ? first : first + " " + last;
        return new User(
                rs.getLong("id"),
                rs.getString("korisnicko_ime"),
                rs.getString("lozinka_hash"),
                fullName,
                rs.getString("email"),
                Role.valueOf(rs.getString("uloga").trim().toUpperCase()),
                rs.getBoolean("aktivan"));
    }
}
