package org.example.dao;

import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.model.SupplementRequest;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class SupplementRequestDao {
    public record Context(StatusPrijave applicationStatus, StatusKonkursa competitionStatus,
                          LocalDateTime deadline, LocalDateTime databaseNow) {}

    /** Zaključani statusi prijave, konkursa i aktivne dodjele; prava se provjeravaju pri svakom upisu. */
    public Optional<Context> lockContext(Connection connection, long applicationId, long reviewerId)
            throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT p.status AS application_status, k.status AS competition_status, k.rok_dopune, UTC_TIMESTAMP(6) AS now_utc
                FROM prijave p
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN dodjele_prijava d ON d.prijava_id = p.id
                JOIN clanovi_komisije_konkursa c ON c.konkurs_id = p.konkurs_id
                    AND c.korisnik_id = d.komisija_korisnik_id
                WHERE p.id = ? AND d.komisija_korisnik_id = ?
                    AND d.status IN ('DODIJELJENA','U_OBRADI') AND c.aktivan = TRUE
                FOR UPDATE
                """, row -> new Context(JdbcQueries.readEnum(row, "application_status", StatusPrijave.class),
                JdbcQueries.readEnum(row, "competition_status", StatusKonkursa.class),
                row.getObject("rok_dopune", LocalDateTime.class), row.getObject("now_utc", LocalDateTime.class)), applicationId, reviewerId);
    }

    public record Replacement(long applicationId, long requirementId, Long memberId, int number, int version,
                              StatusKonkursa competitionStatus, LocalDateTime deadline, LocalDateTime databaseNow) {}

    /** Vlasništvo, zatražena dopuna i najnovija verzija provjeravaju se pod zaključavanjem. */
    public Optional<Replacement> lockReplacement(Connection connection, long studentId, long documentId)
            throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT p.id AS application_id, d.zahtjev_dokumenta_id, d.clan_domacinstva_id,
                       d.redni_broj, d.verzija, k.status AS competition_status, k.rok_dopune, UTC_TIMESTAMP(6) AS now_utc
                FROM dokumenti_prijave d
                JOIN prijave p ON p.id = d.prijava_id
                JOIN konkursi k ON k.id = p.konkurs_id
                WHERE p.student_id = ? AND d.id = ?
                    AND p.status = 'DOPUNA_TRAZENA' AND d.status = 'DOPUNA_TRAZENA'
                    AND NOT EXISTS (
                        SELECT 1 FROM dokumenti_prijave noviji
                        WHERE noviji.prijava_id = d.prijava_id
                            AND noviji.zahtjev_dokumenta_id = d.zahtjev_dokumenta_id
                            AND noviji.subjekt_kljuc = d.subjekt_kljuc
                            AND noviji.redni_broj = d.redni_broj AND noviji.verzija > d.verzija
                    )
                FOR UPDATE
                """, row -> new Replacement(row.getLong("application_id"), row.getLong("zahtjev_dokumenta_id"),
                row.getObject("clan_domacinstva_id", Long.class), row.getInt("redni_broj"), row.getInt("verzija"),
                JdbcQueries.readEnum(row, "competition_status", StatusKonkursa.class),
                row.getObject("rok_dopune", LocalDateTime.class), row.getObject("now_utc", LocalDateTime.class)), studentId, documentId);
    }

    public boolean hasOutstanding(Connection connection, long applicationId) throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT d.id FROM dokumenti_prijave d
                WHERE d.prijava_id = ? AND d.status = 'DOPUNA_TRAZENA'
                    AND NOT EXISTS (
                        SELECT 1 FROM dokumenti_prijave noviji
                        WHERE noviji.prijava_id = d.prijava_id
                            AND noviji.zahtjev_dokumenta_id = d.zahtjev_dokumenta_id
                            AND noviji.subjekt_kljuc = d.subjekt_kljuc
                            AND noviji.redni_broj = d.redni_broj AND noviji.verzija > d.verzija
                    )
                LIMIT 1 FOR UPDATE
                """, row -> row.getLong(1), applicationId).isPresent();
    }

    public Optional<StatusPrijave> currentStatus(Connection connection, long applicationId) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT status FROM prijave WHERE id = ? FOR UPDATE",
                row -> JdbcQueries.readEnum(row, "status", StatusPrijave.class), applicationId);
    }

    /** Samo neriješene dopune posljednjih verzija vlastitih prijava. Ne zavisi od otvorenih konkursa. */
    public List<SupplementRequest> findForStudent(Connection connection, long studentId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT p.id AS application_id, d.id AS document_id, k.naziv, p.broj_protokola, t.naziv AS document_type,
                       f.originalni_naziv, d.verzija, d.napomena_komisije, k.rok_dopune, d.pregledano_at
                FROM prijave p
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN dokumenti_prijave d ON d.prijava_id = p.id
                JOIN pdf_datoteke f ON f.id = d.pdf_datoteka_id
                JOIN zahtjevi_dokumenata z ON z.id = d.zahtjev_dokumenta_id
                JOIN tipovi_dokumenata t ON t.id = z.tip_dokumenta_id
                WHERE p.student_id = ? AND p.status = 'DOPUNA_TRAZENA'
                    AND d.status = 'DOPUNA_TRAZENA'
                    AND NOT EXISTS (
                        SELECT 1 FROM dokumenti_prijave noviji
                        WHERE noviji.prijava_id = d.prijava_id
                            AND noviji.zahtjev_dokumenta_id = d.zahtjev_dokumenta_id
                            AND noviji.subjekt_kljuc = d.subjekt_kljuc
                            AND noviji.redni_broj = d.redni_broj AND noviji.verzija > d.verzija
                    )
                ORDER BY d.pregledano_at DESC, d.id DESC
                """, row -> new SupplementRequest(row.getLong("application_id"), row.getLong("document_id"), row.getString("naziv"),
                row.getString("broj_protokola"), row.getString("document_type"), row.getString("originalni_naziv"),
                row.getInt("verzija"), row.getString("napomena_komisije"),
                row.getObject("rok_dopune", LocalDateTime.class),
                row.getObject("pregledano_at", LocalDateTime.class)), studentId);
    }
}
