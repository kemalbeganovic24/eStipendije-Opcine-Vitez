package org.example.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/** Čitanje revizijskog traga (audit_log je samo za dodavanje, ovdje se ništa ne mijenja). */
public final class AuditLogDao {

    public record Filter(String action, String entity, String user, LocalDateTime fromUtc, LocalDateTime toUtc) {}

    public record Row(long id, LocalDateTime time, String user, String role, String action, String entity,
                      Long entityId, String description, String ip, String oldValue, String newValue) {}

    public List<Row> find(Connection connection, Filter filter, int limit) throws SQLException {
        String action = blankToNull(filter.action());
        String entity = like(filter.entity());
        String user = like(filter.user());
        return JdbcQueries.findAll(connection, """
                SELECT a.id, a.vrijeme_akcije, CONCAT_WS(' ', k.ime, k.prezime, CONCAT('(', k.korisnicko_ime, ')')) AS korisnik,
                       a.uloga_snapshot, a.akcija, a.entitet, a.entitet_id, a.opis, a.ip_adresa,
                       CAST(a.stara_vrijednost AS CHAR) AS stara, CAST(a.nova_vrijednost AS CHAR) AS nova
                FROM audit_log a
                LEFT JOIN korisnici k ON k.id = a.korisnik_id
                WHERE (? IS NULL OR a.akcija = ?)
                  AND (? IS NULL OR a.entitet LIKE ?)
                  AND (? IS NULL OR CONCAT_WS(' ', k.ime, k.prezime, k.korisnicko_ime) LIKE ?)
                  AND (? IS NULL OR a.vrijeme_akcije >= ?)
                  AND (? IS NULL OR a.vrijeme_akcije <= ?)
                ORDER BY a.id DESC
                LIMIT ?
                """, row -> new Row(row.getLong("id"), row.getObject("vrijeme_akcije", LocalDateTime.class),
                        row.getString("korisnik"), row.getString("uloga_snapshot"), row.getString("akcija"),
                        row.getString("entitet"), row.getObject("entitet_id", Long.class), row.getString("opis"),
                        row.getString("ip_adresa"), row.getString("stara"), row.getString("nova")),
                action, action, entity, entity, user, user,
                filter.fromUtc(), filter.fromUtc(), filter.toUtc(), filter.toUtc(), limit);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String like(String value) {
        String text = blankToNull(value);
        return text == null ? null : "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
