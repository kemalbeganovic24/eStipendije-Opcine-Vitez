package org.example.dao;

import org.example.model.SkalaInterval;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Intervali skale kriterija (tabela skale_kriterija). */
public final class ScaleDao {

    public Optional<BigDecimal> highestPointsForUpdate(Connection connection, long criterionId) throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT bodovi FROM skale_kriterija WHERE kriterij_id = ?
                ORDER BY bodovi DESC LIMIT 1 FOR UPDATE
                """, row -> row.getBigDecimal("bodovi"), criterionId);
    }

    public List<SkalaInterval> findByCriterionId(Connection connection, long criterionId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT id, kriterij_id, od_vrijednost, do_vrijednost, bodovi
                FROM skale_kriterija WHERE kriterij_id = ? ORDER BY od_vrijednost
                """, ScaleDao::map, criterionId);
    }

    public List<SkalaInterval> findByCompetitionId(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT s.id, s.kriterij_id, s.od_vrijednost, s.do_vrijednost, s.bodovi
                FROM skale_kriterija s JOIN kriteriji_bodovanja k ON k.id = s.kriterij_id
                WHERE k.konkurs_id = ? ORDER BY s.kriterij_id, s.od_vrijednost
                """, ScaleDao::map, competitionId);
    }

    public int countByCriterionId(Connection connection, long criterionId) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT COUNT(*) FROM skale_kriterija WHERE kriterij_id = ?",
                row -> row.getInt(1), criterionId).orElse(0);
    }

    public long insert(Connection connection, long criterionId, java.math.BigDecimal from, java.math.BigDecimal to,
                       java.math.BigDecimal points) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO skale_kriterija (kriterij_id, od_vrijednost, do_vrijednost, bodovi)
                VALUES (?, ?, ?, ?)
                """, criterionId, from, to, points);
    }

    public boolean delete(Connection connection, long criterionId, long bandId) throws SQLException {
        return JdbcQueries.modify(connection, "DELETE FROM skale_kriterija WHERE id = ? AND kriterij_id = ?",
                bandId, criterionId);
    }

    private static SkalaInterval map(ResultSet row) throws SQLException {
        return new SkalaInterval(row.getLong("id"), row.getLong("kriterij_id"), row.getBigDecimal("od_vrijednost"),
                row.getBigDecimal("do_vrijednost"), row.getBigDecimal("bodovi"));
    }
}
