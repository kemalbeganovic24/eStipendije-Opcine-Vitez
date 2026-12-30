package org.example.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public final class TieBreakDao {

    public record Competition(long id, String name) {}

    public record Rule(long competitionId, Long categoryId, String category, int priority, String rule) {}

    public List<Competition> findCompetitions(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT id, naziv FROM konkursi ORDER BY id DESC",
                row -> new Competition(row.getLong("id"), row.getString("naziv")));
    }

    public List<Rule> findRules(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT p.konkurs_id, p.kategorija_id, kat.naziv AS kategorija, p.prioritet, p.pravilo
                FROM pravila_izjednacenja p
                LEFT JOIN kategorije_stipendija kat ON kat.id = p.kategorija_id
                WHERE p.konkurs_id = ?
                ORDER BY p.kategorija_id IS NOT NULL, kat.naziv, p.prioritet
                """, row -> new Rule(row.getLong("konkurs_id"), row.getObject("kategorija_id", Long.class),
                row.getString("kategorija"), row.getInt("prioritet"), row.getString("pravilo")), competitionId);
    }
}
