package org.example.dao;

import org.example.model.StatusUgovora;
import org.example.model.Ugovor;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class ContractDao {
    public long insert(Connection connection, Ugovor contract) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO ugovori (prijava_id, rang_stavka_id, sablon_id, broj_ugovora, broj_racuna_snapshot,
                    naziv_banke_snapshot, datum_ugovora, mjesecni_iznos, broj_rata, kreirao_korisnik_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, contract.getPrijavaId(), contract.getRangStavkaId(), contract.getSablonId(), contract.getBrojUgovora(),
                contract.getBrojRacunaSnapshot(), contract.getNazivBankeSnapshot(), contract.getDatumUgovora(),
                contract.getMjesecniIznos(), contract.getBrojRata(), contract.getKreiraoKorisnikId());
    }

    public Optional<Ugovor> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM ugovori WHERE id = ?", ContractDao::map, id);
    }

    public Optional<Ugovor> findByNumber(Connection connection, String number) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM ugovori WHERE broj_ugovora = ?", ContractDao::map, number);
    }

    public Optional<Ugovor> findByApplicationId(Connection connection, long applicationId) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM ugovori WHERE prijava_id = ?", ContractDao::map, applicationId);
    }

    public List<Ugovor> findByCompetitionId(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT u.* FROM ugovori u JOIN prijave p ON p.id = u.prijava_id WHERE p.konkurs_id = ? ORDER BY u.id
                """, ContractDao::map, competitionId);
    }

    public boolean updateTerms(Connection connection, Ugovor contract) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE ugovori SET broj_racuna_snapshot = ?, naziv_banke_snapshot = ?, datum_ugovora = ?,
                                   mjesecni_iznos = ?, broj_rata = ?
                WHERE id = ? AND status IN ('NACRT', 'PRIPREMLJEN')
                """, contract.getBrojRacunaSnapshot(), contract.getNazivBankeSnapshot(), contract.getDatumUgovora(),
                contract.getMjesecniIznos(), contract.getBrojRata(), contract.getId());
    }

    public boolean updateStatus(Connection connection, long id, StatusUgovora expectedStatus, StatusUgovora status,
                                LocalDate signingDate, Long pdfId) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE ugovori SET status = ?, datum_potpisivanja = ?, pdf_datoteka_id = ?
                WHERE id = ? AND status = ?
                """, status, signingDate, pdfId, id, expectedStatus);
    }

    private static Ugovor map(ResultSet row) throws SQLException {
        Ugovor contract = new Ugovor(row.getLong("prijava_id"), row.getLong("rang_stavka_id"), row.getLong("sablon_id"),
                row.getString("broj_ugovora"), row.getString("broj_racuna_snapshot"), row.getString("naziv_banke_snapshot"),
                row.getObject("datum_ugovora", LocalDate.class), row.getBigDecimal("mjesecni_iznos"),
                row.getInt("broj_rata"), row.getLong("kreirao_korisnik_id"));
        contract.setId(row.getLong("id"));
        contract.setDatumPotpisivanja(row.getObject("datum_potpisivanja", LocalDate.class));
        contract.setUkupniIznos(row.getBigDecimal("ukupni_iznos"));
        contract.setStatus(JdbcQueries.readEnum(row, "status", StatusUgovora.class));
        contract.setPdfDatotekaId(row.getObject("pdf_datoteka_id", Long.class));
        contract.setKreiranAt(row.getObject("kreirano_at", LocalDateTime.class));
        return contract;
    }
}
