package org.example.dao;

import org.example.model.Assignment;
import org.example.model.StatusDodjele;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class AssignmentDao {
    public long insert(Connection connection, Assignment assignment) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO dodjele_prijava (prijava_id, komisija_korisnik_id, dodijelio_korisnik_id, napomena)
                VALUES (?, ?, ?, ?)
                """, assignment.getPrijavaId(), assignment.getKomisijaKorisnikId(),
                assignment.getDodijelioKorisnikId(), assignment.getNapomena());
    }

    public Optional<Assignment> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM dodjele_prijava WHERE id = ?", AssignmentDao::map, id);
    }

    public Optional<Assignment> findByApplicationId(Connection connection, long applicationId) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM dodjele_prijava WHERE prijava_id = ?", AssignmentDao::map, applicationId);
    }

    public List<Assignment> findByReviewerId(Connection connection, long reviewerId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM dodjele_prijava WHERE komisija_korisnik_id = ? ORDER BY id",
                AssignmentDao::map, reviewerId);
    }

    /** Zaključava dodjelu i članstvo dok traje provjera pristupa prijavi. */
    public boolean lockReviewAccess(Connection connection, long applicationId, long reviewerId) throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT d.id FROM dodjele_prijava d
                JOIN prijave p ON p.id = d.prijava_id
                JOIN clanovi_komisije_konkursa c ON c.konkurs_id = p.konkurs_id
                    AND c.korisnik_id = d.komisija_korisnik_id
                WHERE d.prijava_id = ? AND d.komisija_korisnik_id = ?
                  AND d.status <> 'OTKAZANA' AND c.aktivan = TRUE
                FOR UPDATE
                """, row -> row.getLong(1), applicationId, reviewerId).isPresent();
    }

    public boolean lockDecisionAccess(Connection connection, long applicationId, long reviewerId) throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT d.id FROM dodjele_prijava d
                JOIN prijave p ON p.id = d.prijava_id
                JOIN clanovi_komisije_konkursa c ON c.konkurs_id = p.konkurs_id
                    AND c.korisnik_id = d.komisija_korisnik_id
                WHERE d.prijava_id = ? AND d.komisija_korisnik_id = ?
                  AND d.status IN ('DODIJELJENA','U_OBRADI') AND c.aktivan = TRUE
                  AND p.status IN ('PODNESENA','U_PROVJERI','DOPUNA_TRAZENA')
                FOR UPDATE
                """, row -> row.getLong(1), applicationId, reviewerId).isPresent();
    }

    public boolean updateStatus(Connection connection, long id, long reviewerId, StatusDodjele expectedStatus,
                                StatusDodjele status, String note) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE dodjele_prijava SET status = ?, napomena = ?,
                    zavrseno_at = CASE WHEN ? = 'ZAVRSENA' THEN UTC_TIMESTAMP(6) ELSE NULL END
                WHERE id = ? AND komisija_korisnik_id = ? AND status = ? AND status <> ?
                """, status, note, status, id, reviewerId, expectedStatus, status);
    }

    public boolean reassign(Connection connection, long id, long previousReviewerId, long reviewerId,
                            long assignedById, String note) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE dodjele_prijava SET komisija_korisnik_id = ?, dodijelio_korisnik_id = ?, napomena = ?,
                    status = 'DODIJELJENA', dodijeljeno_at = UTC_TIMESTAMP(6), zavrseno_at = NULL
                WHERE id = ? AND komisija_korisnik_id = ? AND komisija_korisnik_id <> ?
                """, reviewerId, assignedById, note, id, previousReviewerId, reviewerId);
    }

    private static Assignment map(ResultSet row) throws SQLException {
        Assignment assignment = new Assignment(row.getLong("prijava_id"), row.getLong("komisija_korisnik_id"),
                row.getLong("dodijelio_korisnik_id"));
        assignment.setId(row.getLong("id"));
        assignment.setStatus(JdbcQueries.readEnum(row, "status", StatusDodjele.class));
        assignment.setDodijeljenoAt(row.getObject("dodijeljeno_at", LocalDateTime.class));
        assignment.setZavrsenoAt(row.getObject("zavrseno_at", LocalDateTime.class));
        assignment.setNapomena(row.getString("napomena"));
        return assignment;
    }
}
