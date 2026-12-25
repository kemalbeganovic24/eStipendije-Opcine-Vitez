package org.example.dao;

import org.example.model.IzvorBodovanja;
import org.example.model.TipDokumenta;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/** Šifrarnici izvora bodovanja i tipova dokumenata. */
public final class ReferenceDao {

    public List<IzvorBodovanja> findScoringSources(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection,
                "SELECT sifra, naziv, tip_vrijednosti, nacin_dobavljanja FROM izvori_bodovanja ORDER BY naziv",
                row -> new IzvorBodovanja(row.getString("sifra"), row.getString("naziv"),
                        row.getString("tip_vrijednosti"), row.getString("nacin_dobavljanja")));
    }

    public List<TipDokumenta> findDocumentTypes(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT id, sifra, naziv FROM tipovi_dokumenata ORDER BY naziv",
                row -> new TipDokumenta(row.getInt("id"), row.getString("sifra"), row.getString("naziv")));
    }

    public int insertDocumentType(Connection connection, String code, String name) throws SQLException {
        return Math.toIntExact(JdbcQueries.insert(connection,
                "INSERT INTO tipovi_dokumenata (sifra, naziv) VALUES (?, ?)", code, name));
    }
}
