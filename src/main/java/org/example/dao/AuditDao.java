package org.example.dao;

import org.example.model.AkcijaAuditLog;
import org.example.model.AuditLog;
import org.example.model.Assignment;
import org.example.util.DatabaseConnection;
import org.example.util.ConnectionProvider;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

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

    /** Audit novih dodjela u istoj transakciji, bez dohvata generisanih ključeva po redu. */
    public void logDistributedAssignments(Connection connection, List<Assignment> assignments) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO audit_log (korisnik_id, akcija, entitet, entitet_id, opis)
                SELECT dodijelio_korisnik_id, 'INSERT', 'dodjele_prijava', id, ?
                FROM dodjele_prijava WHERE prijava_id = ? AND komisija_korisnik_id = ?
                  AND dodijelio_korisnik_id = ?
                """)) {
            int pending = 0;
            for (Assignment assignment : assignments) {
                statement.setString(1, "Automatska raspodjela: prijava " + assignment.getPrijavaId()
                        + ", član komisije " + assignment.getKomisijaKorisnikId());
                statement.setLong(2, assignment.getPrijavaId());
                statement.setLong(3, assignment.getKomisijaKorisnikId());
                statement.setLong(4, assignment.getDodijelioKorisnikId());
                statement.addBatch();
                if (++pending == 500) {
                    JdbcQueries.executeBatchExactly(statement, pending);
                    pending = 0;
                }
            }
            if (pending > 0) JdbcQueries.executeBatchExactly(statement, pending);
        }
    }

    public long insert(Connection connection, AuditLog event) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO audit_log (korisnik_id, akcija, entitet, entitet_id, stara_vrijednost, nova_vrijednost,
                                      opis, ip_adresa)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, event.getKorisnikId(), event.getAkcija(), event.getEntitet(), event.getEntitetId(),
                event.getStaraVrijednost(), event.getNovaVrijednost(), event.getOpis(), event.getIpAdresa());
    }

    public Optional<AuditLog> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM audit_log WHERE id = ?", AuditDao::map, id);
    }

    public List<AuditLog> findByEntity(Connection connection, String entity, Long entityId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT * FROM audit_log WHERE entitet = ? AND entitet_id <=> ? ORDER BY vrijeme_akcije DESC, id DESC
                """, AuditDao::map, entity, entityId);
    }

    private static AuditLog map(ResultSet row) throws SQLException {
        AuditLog event = new AuditLog(row.getObject("korisnik_id", Long.class), row.getString("uloga_snapshot"),
                JdbcQueries.readEnum(row, "akcija", AkcijaAuditLog.class), row.getString("entitet"),
                row.getObject("entitet_id", Long.class));
        event.setId(row.getLong("id"));
        event.setStaraVrijednost(row.getString("stara_vrijednost"));
        event.setNovaVrijednost(row.getString("nova_vrijednost"));
        event.setOpis(row.getString("opis"));
        event.setIpAdresa(row.getString("ip_adresa"));
        event.setVrijemeAkcije(row.getObject("vrijeme_akcije", LocalDateTime.class));
        return event;
    }
}
