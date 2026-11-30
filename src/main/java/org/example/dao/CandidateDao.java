package ba.vitez.estipendija.dao;

import ba.vitez.estipendija.util.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

/**
 * Kandidat = student. Tacno jedan red po nalogu s ulogom STUDENT (kandidati.korisnik_id je jedinstven).
 * Ime, prezime i email se ne cuvaju ovdje nego u tabeli korisnici.
 */
public class CandidateDao {

    public Optional<Long> findIdByUserId(long userId) throws SQLException {
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id FROM kandidati WHERE korisnik_id = ?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getLong(1)) : Optional.empty();
            }
        }
    }

    /** Vraca id kandidata za studenta; ako red ne postoji, pravi prazan profil. */
    public long ensureForUser(long userId) throws SQLException {
        Optional<Long> existing = findIdByUserId(userId);
        if (existing.isPresent()) {
            return existing.get();
        }
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO kandidati (korisnik_id) VALUES (?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }
}
