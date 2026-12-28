package org.example.dao;

import org.example.model.Appeal;
import org.example.model.StatusZalbe;

import java.math.BigDecimal;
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

    /** Red studentskog prikaza: prijava na objavljenoj preliminarnoj listi i (eventualna) žalba na nju. */
    public record StudentRow(long applicationId, String protocol, String competition, String category,
                             long rankListId, int version, int position, BigDecimal total,
                             String itemStatus, LocalDateTime deadline, LocalDateTime now,
                             Long appealId, StatusZalbe appealStatus, LocalDateTime submittedAt,
                             String decision, LocalDateTime resolvedAt) {}

    /** Red evidencije žalbi za komisiju i administratora. */
    public record ReviewRow(long appealId, long applicationId, String protocol, long competitionId,
                            String competition, String category, int version, Integer position,
                            BigDecimal total, String student, String text, StatusZalbe status,
                            LocalDateTime submittedAt, String decision, String resolver,
                            LocalDateTime resolvedAt) {}

    public List<StudentRow> findStudentRows(Connection connection, long userId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT p.id AS prijava_id, p.broj_protokola, k.naziv AS konkurs, kat.naziv AS kategorija,
                       rl.id AS lista_id, rl.verzija_broj, st.pozicija, st.ukupno_bodova, st.status_stipendije,
                       k.rok_zalbi, UTC_TIMESTAMP(6) AS sada,
                       z.id AS zalba_id, z.status AS zalba_status, z.podnesena_at, z.odluka_obrazlozenje,
                       z.rijeseno_at
                FROM prijave p
                JOIN studenti s ON s.id = p.student_id
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN kategorije_stipendija kat ON kat.id = p.kategorija_id
                JOIN rang_liste rl ON rl.kategorija_id = p.kategorija_id
                     AND rl.tip_liste = 'PRELIMINARNA' AND rl.status = 'OBJAVLJENA'
                JOIN rang_lista_stavke st ON st.rang_lista_id = rl.id AND st.prijava_id = p.id
                LEFT JOIN zalbe z ON z.prijava_id = p.id AND z.rang_lista_id = rl.id
                WHERE s.korisnik_id = ?
                ORDER BY rl.datum_objave DESC, p.id DESC
                """, row -> new StudentRow(row.getLong("prijava_id"), row.getString("broj_protokola"),
                row.getString("konkurs"), row.getString("kategorija"), row.getLong("lista_id"),
                row.getInt("verzija_broj"), row.getInt("pozicija"), row.getBigDecimal("ukupno_bodova"),
                row.getString("status_stipendije"), row.getObject("rok_zalbi", LocalDateTime.class),
                row.getObject("sada", LocalDateTime.class), row.getObject("zalba_id", Long.class),
                row.getString("zalba_status") == null ? null
                        : StatusZalbe.valueOf(row.getString("zalba_status")),
                row.getObject("podnesena_at", LocalDateTime.class), row.getString("odluka_obrazlozenje"),
                row.getObject("rijeseno_at", LocalDateTime.class)), userId);
    }

    public boolean studentOwnsApplication(Connection connection, long applicationId, long userId)
            throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT 1 FROM prijave p JOIN studenti s ON s.id = p.student_id
                WHERE p.id = ? AND s.korisnik_id = ?
                """, row -> 1, applicationId, userId).isPresent();
    }

    /** reviewerId == null znači administrator (sve žalbe); inače samo konkursi na kojima je član imenovan. */
    public List<ReviewRow> findReviewRows(Connection connection, Long reviewerId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT z.id, z.prijava_id, p.broj_protokola, p.konkurs_id, k.naziv AS konkurs,
                       kat.naziv AS kategorija, rl.verzija_broj, st.pozicija, st.ukupno_bodova,
                       st.ime_studenta_snapshot, st.prezime_studenta_snapshot, z.tekst_zalbe, z.status,
                       z.podnesena_at, z.odluka_obrazlozenje, z.rijeseno_at, ru.ime AS r_ime, ru.prezime AS r_prezime
                FROM zalbe z
                JOIN prijave p ON p.id = z.prijava_id
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN kategorije_stipendija kat ON kat.id = p.kategorija_id
                JOIN rang_liste rl ON rl.id = z.rang_lista_id
                LEFT JOIN rang_lista_stavke st ON st.rang_lista_id = z.rang_lista_id AND st.prijava_id = z.prijava_id
                LEFT JOIN korisnici ru ON ru.id = z.rijesio_korisnik_id
                WHERE (? IS NULL OR EXISTS (SELECT 1 FROM clanovi_komisije_konkursa ck
                        WHERE ck.konkurs_id = p.konkurs_id AND ck.korisnik_id = ? AND ck.aktivan = TRUE))
                ORDER BY z.podnesena_at DESC, z.id DESC
                """, row -> new ReviewRow(row.getLong("id"), row.getLong("prijava_id"),
                row.getString("broj_protokola"), row.getLong("konkurs_id"), row.getString("konkurs"),
                row.getString("kategorija"), row.getInt("verzija_broj"), row.getObject("pozicija", Integer.class),
                row.getBigDecimal("ukupno_bodova"),
                row.getString("ime_studenta_snapshot") == null ? "—"
                        : row.getString("ime_studenta_snapshot") + " " + row.getString("prezime_studenta_snapshot"),
                row.getString("tekst_zalbe"), StatusZalbe.valueOf(row.getString("status")),
                row.getObject("podnesena_at", LocalDateTime.class), row.getString("odluka_obrazlozenje"),
                row.getString("r_ime") == null ? null : row.getString("r_ime") + " " + row.getString("r_prezime"),
                row.getObject("rijeseno_at", LocalDateTime.class)), reviewerId, reviewerId);
    }

    /** Imenovani aktivni član komisije konkursa na koji se žalba odnosi. */
    public boolean isAppointedMember(Connection connection, long appealId, long userId) throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT 1 FROM zalbe z JOIN prijave p ON p.id = z.prijava_id
                JOIN clanovi_komisije_konkursa ck ON ck.konkurs_id = p.konkurs_id
                WHERE z.id = ? AND ck.korisnik_id = ? AND ck.aktivan = TRUE
                """, row -> 1, appealId, userId).isPresent();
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
