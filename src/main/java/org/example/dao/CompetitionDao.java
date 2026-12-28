package org.example.dao;

import org.example.model.Konkurs;
import org.example.model.StatusKonkursa;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class CompetitionDao {
    public long insert(Connection connection, Konkurs competition) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO konkursi (naziv, akademska_godina, opis, ukupan_budzet, broj_stipendija,
                                     datum_od, datum_do, rok_dopune, rok_zalbi, status, kreirao_korisnik_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, competition.getNaziv(), competition.getAkademskaGodina(), competition.getOpis(),
                competition.getUkupanBudzet(), competition.getBrojStipendija(), competition.getDatumOd(),
                competition.getDatumDo(), competition.getRokDopune(), competition.getRokZalbi(),
                competition.getStatus(), competition.getKreiraoKorisnikId());
    }

    public Optional<Konkurs> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM konkursi WHERE id = ?", CompetitionDao::map, id);
    }

    public List<Konkurs> findAssignedCompetitions(Connection connection, long reviewerId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT k.* FROM konkursi k
                WHERE EXISTS (
                    SELECT 1 FROM prijave p
                    JOIN dodjele_prijava d ON d.prijava_id = p.id
                    JOIN clanovi_komisije_konkursa c ON c.konkurs_id = p.konkurs_id
                        AND c.korisnik_id = d.komisija_korisnik_id
                    WHERE p.konkurs_id = k.id AND d.komisija_korisnik_id = ?
                        AND d.status <> 'OTKAZANA' AND c.aktivan = TRUE
                )
                ORDER BY k.datum_od DESC, k.id
                """, CompetitionDao::map, reviewerId);
    }

    /** Imenovanje je dovoljno za pregled konkursa i prije raspodjele prijava. */
    public List<Konkurs> findCommitteeCompetitions(Connection connection, long reviewerId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT k.* FROM konkursi k
                JOIN clanovi_komisije_konkursa c ON c.konkurs_id = k.id
                WHERE c.korisnik_id = ? AND c.aktivan = TRUE AND k.status <> 'NACRT'
                ORDER BY k.datum_od DESC, k.id
                """, CompetitionDao::map, reviewerId);
    }

    public Optional<Konkurs> findCommitteeCompetition(Connection connection, long reviewerId, long competitionId)
            throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT k.* FROM konkursi k
                JOIN clanovi_komisije_konkursa c ON c.konkurs_id = k.id
                WHERE c.korisnik_id = ? AND c.aktivan = TRUE AND k.status <> 'NACRT' AND k.id = ?
                """, CompetitionDao::map, reviewerId, competitionId);
    }

    public List<Konkurs> findAll(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM konkursi ORDER BY datum_od DESC, id", CompetitionDao::map);
    }

    public List<Konkurs> findByStatus(Connection connection, StatusKonkursa status) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM konkursi WHERE status = ? ORDER BY datum_od DESC, id",
                CompetitionDao::map, status);
    }

    public Optional<Konkurs> findByIdForUpdate(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM konkursi WHERE id = ? FOR UPDATE",
                CompetitionDao::map, id);
    }

    /** Više studenata može uređivati svoje nacrte dok je status konkursa stabilan. */
    public Optional<Konkurs> findForApplication(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM konkursi WHERE id = ? FOR SHARE", CompetitionDao::map, id);
    }

    public boolean update(Connection connection, Konkurs competition, StatusKonkursa expectedStatus) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE konkursi SET naziv = ?, akademska_godina = ?, opis = ?, ukupan_budzet = ?, broj_stipendija = ?,
                                    datum_od = ?, datum_do = ?, rok_dopune = ?, rok_zalbi = ?, status = ?,
                                    izmijenio_korisnik_id = ?
                WHERE id = ? AND status = ?
                """, competition.getNaziv(), competition.getAkademskaGodina(), competition.getOpis(),
                competition.getUkupanBudzet(), competition.getBrojStipendija(), competition.getDatumOd(),
                competition.getDatumDo(), competition.getRokDopune(), competition.getRokZalbi(),
                competition.getStatus(), competition.getIzmijenioKorisnikId(), competition.getId(), expectedStatus);
    }

    public boolean deleteDraft(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection, "DELETE FROM konkursi WHERE id = ? AND status = 'NACRT'", id);
    }

    private static Konkurs map(ResultSet row) throws SQLException {
        Konkurs competition = new Konkurs();
        competition.setId(row.getLong("id"));
        competition.setNaziv(row.getString("naziv"));
        competition.setAkademskaGodina(row.getString("akademska_godina"));
        competition.setOpis(row.getString("opis"));
        competition.setUkupanBudzet(row.getBigDecimal("ukupan_budzet"));
        competition.setBrojStipendija(row.getLong("broj_stipendija"));
        competition.setDatumOd(row.getObject("datum_od", LocalDateTime.class));
        competition.setDatumDo(row.getObject("datum_do", LocalDateTime.class));
        competition.setRokDopune(row.getObject("rok_dopune", LocalDateTime.class));
        competition.setRokZalbi(row.getObject("rok_zalbi", LocalDateTime.class));
        competition.setStatus(JdbcQueries.readEnum(row, "status", StatusKonkursa.class));
        competition.setKreiraoKorisnikId(row.getLong("kreirao_korisnik_id"));
        competition.setIzmijenioKorisnikId(row.getObject("izmijenio_korisnik_id", Long.class));
        competition.setKreiranAt(row.getObject("kreiran_at", LocalDateTime.class));
        competition.setAzuriranAt(row.getObject("azuriran_at", LocalDateTime.class));
        return competition;
    }
}
