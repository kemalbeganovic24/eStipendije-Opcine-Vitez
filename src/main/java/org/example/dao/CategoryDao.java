package org.example.dao;

import org.example.model.Kategorija;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public final class CategoryDao {
    public long insert(Connection connection, Kategorija category) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO kategorije_stipendija (konkurs_id, naziv, opis, kvota_stipendija, min_prosjek, aktivna)
                VALUES (?, ?, ?, ?, ?, ?)
                """, category.getKonkursId(), category.getNaziv(), category.getOpis(), category.getKvotaStipendija(),
                category.getMinProsjek(), category.isAktivna());
    }

    public Optional<Kategorija> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM kategorije_stipendija WHERE id = ?", CategoryDao::map, id);
    }

    public List<Kategorija> findByCompetitionId(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM kategorije_stipendija WHERE konkurs_id = ? ORDER BY id",
                CategoryDao::map, competitionId);
    }

    public boolean update(Connection connection, Kategorija category) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE kategorije_stipendija SET naziv = ?, opis = ?, kvota_stipendija = ?, min_prosjek = ?, aktivna = ?
                WHERE id = ?
                """, category.getNaziv(), category.getOpis(), category.getKvotaStipendija(), category.getMinProsjek(),
                category.isAktivna(), category.getId());
    }

    public boolean delete(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection, "DELETE FROM kategorije_stipendija WHERE id = ?", id);
    }

    private static Kategorija map(ResultSet row) throws SQLException {
        Kategorija category = new Kategorija(row.getLong("konkurs_id"), row.getString("naziv"), row.getString("opis"),
                row.getLong("kvota_stipendija"), row.getBigDecimal("min_prosjek"), row.getBoolean("aktivna"));
        category.setId(row.getLong("id"));
        return category;
    }
}
