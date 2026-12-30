package org.example.dao;

import org.example.model.StatusBackupa;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/** Evidencija backup zadataka (backup_evidencija). */
public final class BackupDao {

    public record Row(long id, String user, String fileName, Long sizeBytes, StatusBackupa status,
                      String note, LocalDateTime startedAt, LocalDateTime finishedAt) {}

    public long insertStarted(Connection connection, long userId) throws SQLException {
        return JdbcQueries.insert(connection,
                "INSERT INTO backup_evidencija (pokrenuo_korisnik_id, status) VALUES (?, 'U_TOKU')", userId);
    }

    public boolean finish(Connection connection, long id, StatusBackupa status, String fileName, Long sizeBytes,
                          String note) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE backup_evidencija
                SET status = ?, naziv_fajla = ?, velicina_bajta = ?, napomena = ?,
                    zavrsetak_at = GREATEST(pocetak_at, UTC_TIMESTAMP(6))
                WHERE id = ? AND status = 'U_TOKU'
                """, status, fileName, sizeBytes, note, id);
    }

    public List<Row> findAll(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT b.id, CONCAT_WS(' ', k.ime, k.prezime) AS korisnik, b.naziv_fajla, b.velicina_bajta, b.status,
                       b.napomena, b.pocetak_at, b.zavrsetak_at
                FROM backup_evidencija b JOIN korisnici k ON k.id = b.pokrenuo_korisnik_id
                ORDER BY b.id DESC
                LIMIT 500
                """, row -> new Row(row.getLong("id"), row.getString("korisnik"), row.getString("naziv_fajla"),
                row.getObject("velicina_bajta", Long.class), JdbcQueries.readEnum(row, "status", StatusBackupa.class),
                row.getString("napomena"), row.getObject("pocetak_at", LocalDateTime.class),
                row.getObject("zavrsetak_at", LocalDateTime.class)));
    }
}
