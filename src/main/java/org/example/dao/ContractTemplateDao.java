package org.example.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Verzije šablona ugovora (sabloni_ugovora). Korišteni šablon se ne mijenja, objavljuje se nova verzija. */
public final class ContractTemplateDao {

    public record Template(long id, String name, int version, String content, boolean active,
                           LocalDateTime createdAt) {
        @Override public String toString() {
            return name + " (verzija " + version + ")";
        }
    }

    public int nextVersion(Connection connection, String name) throws SQLException {
        return JdbcQueries.findOne(connection,
                "SELECT COALESCE(MAX(verzija), 0) + 1 AS naredna FROM sabloni_ugovora WHERE naziv = ?",
                row -> row.getInt("naredna"), name).orElse(1);
    }

    public long insert(Connection connection, String name, int version, String content, long userId)
            throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO sabloni_ugovora (naziv, verzija, sadrzaj_sablona, kreirao_korisnik_id)
                VALUES (?, ?, ?, ?)
                """, name, version, content, userId);
    }

    public List<Template> findAll(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection,
                "SELECT * FROM sabloni_ugovora ORDER BY aktivan DESC, naziv, verzija DESC", ContractTemplateDao::map);
    }

    public Optional<Template> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM sabloni_ugovora WHERE id = ?",
                ContractTemplateDao::map, id);
    }

    public boolean deactivate(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection, "UPDATE sabloni_ugovora SET aktivan = FALSE WHERE id = ? AND aktivan = TRUE",
                id);
    }

    private static Template map(java.sql.ResultSet row) throws SQLException {
        return new Template(row.getLong("id"), row.getString("naziv"), row.getInt("verzija"),
                row.getString("sadrzaj_sablona"), row.getBoolean("aktivan"),
                row.getObject("kreirano_at", LocalDateTime.class));
    }
}
