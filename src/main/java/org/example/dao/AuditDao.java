package ba.vitez.estipendija.dao;

import ba.vitez.estipendija.util.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

/** Upis u append-only audit_log (trigger sam postavlja ulogu i vrijeme). */
public class AuditDao {

    public void log(Long userId, String action, String entity, Long entityId, String description)
            throws SQLException {
        try (Connection c = Database.get().getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO audit_log (korisnik_id, akcija, entitet, entitet_id, opis) "
                             + "VALUES (?, ?, ?, ?, ?)")) {
            if (userId == null) {
                ps.setNull(1, Types.BIGINT);
            } else {
                ps.setLong(1, userId);
            }
            ps.setString(2, action);
            ps.setString(3, entity);
            if (entityId == null) {
                ps.setNull(4, Types.BIGINT);
            } else {
                ps.setLong(4, entityId);
            }
            ps.setString(5, description);
            ps.executeUpdate();
        }
    }
}
