package org.example.dao;

import org.example.model.Application;
import org.example.model.CiklusStudija;
import org.example.model.StatusPrijave;
import org.example.model.StudentApplicationResult;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public final class ApplicationDao {
    /** MySQL creates the draft and assigns the protocol number when it is submitted. */
    public long insert(Connection connection, Application application) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO prijave (student_id, konkurs_id, kategorija_id, fakultet_snapshot, univerzitet_snapshot,
                                     smjer_snapshot, ciklus_studija_snapshot, godina_studija_snapshot,
                                     prosjek_ocjena_snapshot, napomena)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, application.getStudentId(), application.getKonkursId(), application.getKategorijaId(),
                application.getFakultetSnapshot(), application.getUniverzitetSnapshot(), application.getSmjerSnapshot(),
                application.getCiklusStudijaSnapshot(), application.getGodinaStudijaSnapshot(),
                application.getProsjekOcjenaSnapshot(), application.getNapomena());
    }

    public Optional<Application> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM prijave WHERE id = ?", ApplicationDao::map, id);
    }

    public Optional<Application> findByIdForUpdate(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM prijave WHERE id = ? FOR UPDATE", ApplicationDao::map, id);
    }

    public Optional<Application> findByStudentAndCompetition(Connection connection, long studentId, long competitionId)
            throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM prijave WHERE student_id = ? AND konkurs_id = ?",
                ApplicationDao::map, studentId, competitionId);
    }

    public List<Application> findByStudentId(Connection connection, long studentId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM prijave WHERE student_id = ? ORDER BY id",
                ApplicationDao::map, studentId);
    }

    public List<StudentApplicationResult> findStudentResults(Connection connection, long userId) throws SQLException {
        // Prvo biramo listu kategorije da izostanak prijave ne vrati rezultat sa starije liste.
        return JdbcQueries.findAll(connection, """
                SELECT k.naziv AS konkurs, k.akademska_godina, kat.naziv AS kategorija,
                       p.broj_protokola, p.vrijeme_zaprimanja, p.status,
                       rl.tip_liste, rl.verzija_broj, rl.datum_objave,
                       st.pozicija, st.ukupno_bodova, st.status_stipendije
                FROM studenti s
                JOIN prijave p ON p.student_id = s.id
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN kategorije_stipendija kat ON kat.id = p.kategorija_id
                LEFT JOIN rang_liste rl ON p.status NOT IN ('DRAFT', 'POVUCENA') AND rl.id = (
                    SELECT r.id FROM rang_liste r
                    WHERE r.kategorija_id = p.kategorija_id AND r.status = 'OBJAVLJENA'
                    ORDER BY CASE WHEN r.tip_liste = 'KONACNA' THEN 0 ELSE 1 END, r.verzija_broj DESC
                    LIMIT 1
                )
                LEFT JOIN rang_lista_stavke st ON st.rang_lista_id = rl.id AND st.prijava_id = p.id
                WHERE s.korisnik_id = ?
                ORDER BY k.akademska_godina DESC, p.id DESC
                """, row -> {
            String type = row.getString("tip_liste");
            var list = type == null ? null : new StudentApplicationResult.PublishedList(
                    "KONACNA".equals(type), row.getInt("verzija_broj"),
                    row.getObject("datum_objave", LocalDateTime.class), row.getObject("pozicija", Integer.class),
                    row.getBigDecimal("ukupno_bodova"), row.getString("status_stipendije"));
            return new StudentApplicationResult(row.getString("konkurs"), row.getString("akademska_godina"),
                    row.getString("kategorija"), row.getString("broj_protokola"),
                    row.getObject("vrijeme_zaprimanja", LocalDateTime.class),
                    JdbcQueries.readEnum(row, "status", StatusPrijave.class), list);
        }, userId);
    }

    public Optional<Application> lockByJmbgAndCompetition(Connection connection, String jmbg, long competitionId)
            throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT p.* FROM prijave p
                JOIN studenti s ON s.id = p.student_id
                WHERE s.jmbg = ? AND p.konkurs_id = ?
                FOR UPDATE
                """, ApplicationDao::map, jmbg, competitionId);
    }

    public List<Application> findByCompetitionId(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM prijave WHERE konkurs_id = ? ORDER BY id",
                ApplicationDao::map, competitionId);
    }

    public List<Application> findAll(Connection connection) throws SQLException {
        return JdbcQueries.findAll(
                connection,
                "SELECT * FROM prijave ORDER BY id DESC",
                ApplicationDao::map
        );
    }
    public List<Application> findFiltered(
            Connection connection,
            Long competitionId,
            StatusPrijave status,
            String search
    ) throws SQLException {

        String sql = """
            SELECT *
            FROM prijave
            WHERE (? IS NULL OR konkurs_id = ?)
              AND (? IS NULL OR status = ?)
              AND (? = '' OR LOWER(COALESCE(broj_protokola, '')) LIKE ?)
            ORDER BY id DESC
            """;

        String searchText = search == null
                ? ""
                : search.trim().toLowerCase();

        return JdbcQueries.findAll(
                connection,
                sql,
                ApplicationDao::map,
                competitionId,
                competitionId,
                status == null ? null : status.name(),
                status == null ? null : status.name(),
                searchText,
                "%" + searchText + "%"
        );
    }
    /** Odvojeno od administratorske liste: samo važeće dodjele prijavljenog člana komisije. */
    public List<Application> findAssignedFiltered(Connection connection, long reviewerId,
            Long competitionId, StatusPrijave status, String search) throws SQLException {
        String searchText = search == null ? "" : search.trim().toLowerCase(java.util.Locale.ROOT);
        return JdbcQueries.findAll(connection, """
                SELECT p.* FROM prijave p
                JOIN dodjele_prijava d ON d.prijava_id = p.id
                JOIN clanovi_komisije_konkursa c ON c.konkurs_id = p.konkurs_id
                    AND c.korisnik_id = d.komisija_korisnik_id
                WHERE d.komisija_korisnik_id = ? AND d.status <> 'OTKAZANA' AND c.aktivan = TRUE
                    AND (? IS NULL OR p.konkurs_id = ?)
                    AND (? IS NULL OR p.status = ?)
                    AND (? = '' OR LOWER(COALESCE(p.broj_protokola, '')) LIKE ?)
                ORDER BY p.id DESC
                """, ApplicationDao::map, reviewerId, competitionId, competitionId,
                status == null ? null : status.name(), status == null ? null : status.name(),
                searchText, "%" + searchText + "%");
    }

    public boolean updateDetails(Connection connection, Application application) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE prijave SET kategorija_id = ?, fakultet_snapshot = ?, univerzitet_snapshot = ?, smjer_snapshot = ?,
                                   ciklus_studija_snapshot = ?, godina_studija_snapshot = ?, prosjek_ocjena_snapshot = ?,
                                   napomena = ?, azuriran_at = UTC_TIMESTAMP(6)
                WHERE id = ? AND status = ? AND status IN ('DRAFT', 'DOPUNA_TRAZENA')
                """, application.getKategorijaId(), application.getFakultetSnapshot(),
                application.getUniverzitetSnapshot(), application.getSmjerSnapshot(), application.getCiklusStudijaSnapshot(),
                application.getGodinaStudijaSnapshot(), application.getProsjekOcjenaSnapshot(), application.getNapomena(),
                application.getId(), application.getStatus());
    }

    public boolean updateStatus(Connection connection, long id, StatusPrijave expectedStatus, StatusPrijave status)
            throws SQLException {
        if (id <= 0 || expectedStatus == null || !expectedStatus.canTransitionTo(status)) {
            return false;
        }
        return JdbcQueries.modify(connection, "UPDATE prijave SET status = ? WHERE id = ? AND status = ? AND status <> ?",
                status, id, expectedStatus, status);
    }

    public boolean deleteDraft(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection, "DELETE FROM prijave WHERE id = ? AND status = 'DRAFT'", id);
    }

    private static Application map(ResultSet row) throws SQLException {
        Application application = new Application(row.getLong("student_id"), row.getLong("konkurs_id"),
                row.getLong("kategorija_id"));
        application.setId(row.getLong("id"));
        application.setFakultetSnapshot(row.getString("fakultet_snapshot"));
        application.setUniverzitetSnapshot(row.getString("univerzitet_snapshot"));
        application.setSmjerSnapshot(row.getString("smjer_snapshot"));
        application.setCiklusStudijaSnapshot(JdbcQueries.readEnum(row, "ciklus_studija_snapshot", CiklusStudija.class));
        application.setGodinaStudijaSnapshot(row.getObject("godina_studija_snapshot", Integer.class));
        application.setProsjekOcjenaSnapshot(row.getBigDecimal("prosjek_ocjena_snapshot"));
        application.setBrojProtokola(row.getString("broj_protokola"));
        application.setVrijemeZaprimanja(row.getObject("vrijeme_zaprimanja", LocalDateTime.class));
        application.setStatus(JdbcQueries.readEnum(row, "status", StatusPrijave.class));
        application.setNapomena(row.getString("napomena"));
        application.setKreiranAt(row.getObject("kreiran_at", LocalDateTime.class));
        application.setAzuriranAt(row.getObject("azuriran_at", LocalDateTime.class));
        return application;
    }
}
