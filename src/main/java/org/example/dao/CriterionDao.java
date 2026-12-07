package org.example.dao;

import org.example.model.Kriterij;
import org.example.model.TipKriterija;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class CriterionDao {
    public long insert(Connection connection, Kriterij criterion) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO kriteriji_bodovanja (konkurs_id, kategorija_id, naziv, opis, tip_kriterija,
                                                izvor_sifra, koeficijent, fiksni_bodovi, max_bodova, aktivan)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, criterion.getKonkursId(), criterion.getKategorijaId(), criterion.getNaziv(), criterion.getOpis(),
                criterion.getTipKriterija(), criterion.getIzvorSifra(), criterion.getKoeficijent(),
                criterion.getFiksniBodovi(), criterion.getMaxBodova(), criterion.isAktivan());
    }

    public Optional<Kriterij> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM kriteriji_bodovanja WHERE id = ?", CriterionDao::map, id);
    }

    public List<Kriterij> findByCompetitionId(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM kriteriji_bodovanja WHERE konkurs_id = ? ORDER BY id",
                CriterionDao::map, competitionId);
    }

    public List<Kriterij> findActiveForCategory(Connection connection, long competitionId, long categoryId)
            throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT k.* FROM kriteriji_bodovanja k
                JOIN kategorije_stipendija c ON c.id = ? AND c.konkurs_id = k.konkurs_id
                WHERE k.konkurs_id = ? AND k.aktivan = TRUE AND (k.kategorija_id IS NULL OR k.kategorija_id = c.id)
                ORDER BY k.id
                """, CriterionDao::map, categoryId, competitionId);
    }

    public boolean update(Connection connection, Kriterij criterion) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE kriteriji_bodovanja SET kategorija_id = ?, naziv = ?, opis = ?, tip_kriterija = ?,
                                               izvor_sifra = ?, koeficijent = ?, fiksni_bodovi = ?, max_bodova = ?, aktivan = ?
                WHERE id = ?
                """, criterion.getKategorijaId(), criterion.getNaziv(), criterion.getOpis(), criterion.getTipKriterija(),
                criterion.getIzvorSifra(), criterion.getKoeficijent(), criterion.getFiksniBodovi(), criterion.getMaxBodova(),
                criterion.isAktivan(), criterion.getId());
    }

    public boolean deactivate(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection,
                "UPDATE kriteriji_bodovanja SET aktivan = FALSE WHERE id = ? AND aktivan = TRUE", id);
    }

    public boolean delete(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection, "DELETE FROM kriteriji_bodovanja WHERE id = ?", id);
    }

    private static Kriterij map(ResultSet row) throws SQLException {
        Kriterij criterion = new Kriterij(row.getLong("konkurs_id"), row.getObject("kategorija_id", Long.class),
                row.getString("naziv"), row.getString("opis"), JdbcQueries.readEnum(row, "tip_kriterija", TipKriterija.class),
                row.getString("izvor_sifra"), row.getBigDecimal("koeficijent"), row.getBigDecimal("fiksni_bodovi"),
                row.getBigDecimal("max_bodova"), row.getBoolean("aktivan"));
        criterion.setId(row.getLong("id"));
        criterion.setKreiranAt(row.getObject("kreiran_at", LocalDateTime.class));
        criterion.setAzuriranAt(row.getObject("azuriran_at", LocalDateTime.class));
        return criterion;
    }
}
