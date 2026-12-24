package org.example.dao;

import org.example.model.KomisijaClan;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/** Imenovanje članova komisije na konkurs (tabela clanovi_komisije_konkursa). */
public final class CommitteeDao {

    public List<KomisijaClan> findByCompetitionId(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT c.korisnik_id, u.ime, u.prezime, u.korisnicko_ime, c.aktivan, c.imenovan_at
                FROM clanovi_komisije_konkursa c
                JOIN korisnici u ON u.id = c.korisnik_id
                WHERE c.konkurs_id = ?
                ORDER BY u.prezime, u.ime, u.korisnicko_ime
                """, CommitteeDao::map, competitionId);
    }

    public record ActiveReviewer(long id, String name) {}

    /** Zaključava aktivna imenovanja i korisničke račune za trajanje raspodjele. */
    public List<ActiveReviewer> lockActiveReviewers(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT u.id, u.ime, u.prezime
                FROM clanovi_komisije_konkursa c
                JOIN korisnici u ON u.id = c.korisnik_id
                JOIN uloge r ON r.id = u.uloga_id
                WHERE c.konkurs_id = ? AND c.aktivan = TRUE AND u.aktivan = TRUE AND r.sifra = 'KOMISIJA'
                ORDER BY u.id FOR UPDATE
                """, row -> new ActiveReviewer(row.getLong(1), row.getString(2) + " " + row.getString(3)),
                competitionId);
    }

    public int countActive(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findOne(connection,
                "SELECT COUNT(*) FROM clanovi_komisije_konkursa WHERE konkurs_id = ? AND aktivan = TRUE",
                row -> row.getInt(1), competitionId).orElse(0);
    }

    /** Imenuje člana; ako je ranije bio deaktiviran, ponovo ga aktivira. */
    public void appoint(Connection connection, long competitionId, long userId) throws SQLException {
        JdbcQueries.modifyAny(connection, """
                INSERT INTO clanovi_komisije_konkursa (konkurs_id, korisnik_id, aktivan)
                VALUES (?, ?, TRUE)
                ON DUPLICATE KEY UPDATE aktivan = TRUE
                """, competitionId, userId);
    }

    public boolean deactivate(Connection connection, long competitionId, long userId) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE clanovi_komisije_konkursa SET aktivan = FALSE
                WHERE konkurs_id = ? AND korisnik_id = ? AND aktivan = TRUE
                """, competitionId, userId);
    }

    public boolean delete(Connection connection, long competitionId, long userId) throws SQLException {
        return JdbcQueries.modify(connection,
                "DELETE FROM clanovi_komisije_konkursa WHERE konkurs_id = ? AND korisnik_id = ?",
                competitionId, userId);
    }

    private static KomisijaClan map(ResultSet row) throws SQLException {
        return new KomisijaClan(row.getLong("korisnik_id"), row.getString("ime"), row.getString("prezime"),
                row.getString("korisnicko_ime"), row.getBoolean("aktivan"),
                row.getObject("imenovan_at", LocalDateTime.class));
    }
}