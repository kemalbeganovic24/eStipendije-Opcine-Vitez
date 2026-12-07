package org.example.dao;

import org.example.model.ScoreItem;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class ScoreDao {
    public long insert(Connection connection, ScoreItem score) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO bodovi_prijave (prijava_id, kriterij_id, ulazna_vrijednost, automatski_bodovi, konacni_bodovi)
                VALUES (?, ?, ?, ?, ?)
                """, score.getPrijavaId(), score.getKriterijId(), score.getUlaznaVrijednost(),
                score.getAutomatskiBodovi(), score.getAutomatskiBodovi());
    }

    public Optional<ScoreItem> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM bodovi_prijave WHERE id = ?", ScoreDao::map, id);
    }

    public Optional<ScoreItem> findByApplicationAndCriterion(Connection connection, long applicationId, long criterionId)
            throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM bodovi_prijave WHERE prijava_id = ? AND kriterij_id = ?",
                ScoreDao::map, applicationId, criterionId);
    }

    public List<ScoreItem> findByApplicationId(Connection connection, long applicationId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM bodovi_prijave WHERE prijava_id = ? ORDER BY kriterij_id",
                ScoreDao::map, applicationId);
    }

    public boolean updateAutomatic(Connection connection, long id, BigDecimal input, BigDecimal automaticPoints)
            throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE bodovi_prijave SET ulazna_vrijednost = ?, automatski_bodovi = ?,
                    konacni_bodovi = CASE WHEN je_rucno_korigovano THEN korigovani_bodovi ELSE ? END
                WHERE id = ?
                """, input, automaticPoints, automaticPoints, id);
    }

    public boolean correct(Connection connection, long id, BigDecimal correctedPoints, String reason, long reviewerId)
            throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE bodovi_prijave SET korigovani_bodovi = ?, konacni_bodovi = ?, je_rucno_korigovano = TRUE,
                                         obrazlozenje_korekcije = ?, korigovao_korisnik_id = ?
                WHERE id = ?
                """, correctedPoints, correctedPoints, reason, reviewerId, id);
    }

    private static ScoreItem map(ResultSet row) throws SQLException {
        ScoreItem score = new ScoreItem(row.getLong("prijava_id"), row.getLong("kriterij_id"),
                row.getBigDecimal("ulazna_vrijednost"), row.getBigDecimal("automatski_bodovi"));
        score.setId(row.getLong("id"));
        score.setKorigovaniBodovi(row.getBigDecimal("korigovani_bodovi"));
        score.setKonacniBodovi(row.getBigDecimal("konacni_bodovi"));
        score.setJeRucnoKorigovano(row.getBoolean("je_rucno_korigovano"));
        score.setObrazlozenjeKorekcije(row.getString("obrazlozenje_korekcije"));
        score.setKorigovaoKorisnikId(row.getObject("korigovao_korisnik_id", Long.class));
        score.setKorigovanoAt(row.getObject("korigovano_at", LocalDateTime.class));
        score.setKreiranAt(row.getObject("kreiran_at", LocalDateTime.class));
        score.setAzuriranAt(row.getObject("azuriran_at", LocalDateTime.class));
        return score;
    }
}
