package org.example.dao;

import org.example.util.DatabaseConnection;
import org.example.util.ConnectionProvider;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

public class AuditDao {


    private final ConnectionProvider connectionProvider;

    public AuditDao() {
        this(DatabaseConnection::getConnection);
    }

    public AuditDao(ConnectionProvider connectionProvider) {
        this.connectionProvider =
                java.util.Objects.requireNonNull(connectionProvider);
    }


    public void log(Long userId, String action, String entity, Long entityId, String description)
            throws SQLException {
        try (Connection c = connectionProvider.getConnection()) {
            log(c, userId, action, entity, entityId, description);
        }
    }

    public void log(Connection c, Long userId, String action, String entity, Long entityId, String description)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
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
