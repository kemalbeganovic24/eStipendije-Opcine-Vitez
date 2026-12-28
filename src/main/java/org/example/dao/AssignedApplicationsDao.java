package org.example.dao;

import org.example.model.AssignedApplicationRow;
import org.example.model.StatusDodjele;
import org.example.model.StatusPrijave;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public final class AssignedApplicationsDao {
    /** VES-55: retrieves only the reviewer's own valid assignments, without document or profile data. */
    public List<AssignedApplicationRow> findReviewOverview(Connection connection, long reviewerId)
            throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT p.id AS prijava_id, p.broj_protokola, p.student_id, p.konkurs_id,
                       k.naziv, k.akademska_godina, p.status AS status_prijave, d.status AS status_dodjele,
                       p.vrijeme_zaprimanja, d.dodijeljeno_at
                FROM dodjele_prijava d
                JOIN prijave p ON p.id = d.prijava_id
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN clanovi_komisije_konkursa c ON c.konkurs_id = p.konkurs_id
                    AND c.korisnik_id = d.komisija_korisnik_id
                WHERE d.komisija_korisnik_id = ? AND d.status <> 'OTKAZANA' AND c.aktivan = TRUE
                ORDER BY d.dodijeljeno_at DESC, p.id DESC
                """, row -> new AssignedApplicationRow(
                row.getLong("prijava_id"), row.getString("broj_protokola"), row.getLong("student_id"),
                row.getLong("konkurs_id"), row.getString("naziv"), row.getString("akademska_godina"),
                JdbcQueries.readEnum(row, "status_prijave", StatusPrijave.class),
                JdbcQueries.readEnum(row, "status_dodjele", StatusDodjele.class),
                row.getObject("vrijeme_zaprimanja", LocalDateTime.class),
                row.getObject("dodijeljeno_at", LocalDateTime.class)), reviewerId);
    }

}
