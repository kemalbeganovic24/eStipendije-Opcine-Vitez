package org.example.dao;

import org.example.model.Appeal;
import org.example.model.StatusZalbe;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class AppealDao {
    public long insert(Connection connection, Appeal appeal) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO zalbe (prijava_id, rang_lista_id, tekst_zalbe, prilog_pdf_id) VALUES (?, ?, ?, ?)
                """, appeal.getPrijavaId(), appeal.getRangListaId(), appeal.getTekstZalbe(), appeal.getPrilogPdfId());
    }

    public Optional<Appeal> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM zalbe WHERE id = ?", AppealDao::map, id);
    }

    public List<Appeal> findByApplicationId(Connection connection, long applicationId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM zalbe WHERE prijava_id = ? ORDER BY podnesena_at, id",
                AppealDao::map, applicationId);
    }

    public List<Appeal> findByRankListId(Connection connection, long rankListId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM zalbe WHERE rang_lista_id = ? ORDER BY podnesena_at, id",
                AppealDao::map, rankListId);
    }

    public boolean startReview(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection, "UPDATE zalbe SET status = 'U_OBRADI' WHERE id = ? AND status = 'PODNESENA'", id);
    }

    public boolean resolve(Connection connection, long id, StatusZalbe decision, String reason, long reviewerId)
            throws SQLException {
        if (decision != StatusZalbe.USVOJENA && decision != StatusZalbe.ODBIJENA) {
            throw new IllegalArgumentException("Odluka mora biti USVOJENA ili ODBIJENA.");
        }
        return JdbcQueries.modify(connection, """
                UPDATE zalbe SET status = ?, odluka_obrazlozenje = ?, rijesio_korisnik_id = ?
                WHERE id = ? AND status IN ('PODNESENA', 'U_OBRADI')
                """, decision, reason, reviewerId, id);
    }

    private static Appeal map(ResultSet row) throws SQLException {
        Appeal appeal = new Appeal(row.getLong("prijava_id"), row.getLong("rang_lista_id"), row.getString("tekst_zalbe"));
        appeal.setId(row.getLong("id"));
        appeal.setPrilogPdfId(row.getObject("prilog_pdf_id", Long.class));
        appeal.setPodnesenaAt(row.getObject("podnesena_at", LocalDateTime.class));
        appeal.setStatus(JdbcQueries.readEnum(row, "status", StatusZalbe.class));
        appeal.setOdlukaObrazlozenje(row.getString("odluka_obrazlozenje"));
        appeal.setRijesioKorisnikId(row.getObject("rijesio_korisnik_id", Long.class));
        appeal.setRijesenoAt(row.getObject("rijeseno_at", LocalDateTime.class));
        return appeal;
    }
}
