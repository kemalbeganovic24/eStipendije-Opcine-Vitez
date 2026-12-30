package org.example.dao;

import org.example.model.StatusUgovora;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Upiti za ekran ugovora: dobitnici bez ugovora, pregled ugovora i podaci za popunjavanje šablona. */
public final class ContractViewDao {

    public record Candidate(long itemId, long applicationId, String protocol, String student, String category,
                            String competition, int position, BigDecimal total, String account, String bank) {}

    public record Row(long id, long applicationId, String number, String student, String competition,
                      String category, BigDecimal monthly, int installments, BigDecimal total,
                      LocalDate contractDate, LocalDate signedDate, StatusUgovora status, boolean hasPdf) {}

    public record RenderData(String number, LocalDate contractDate, BigDecimal monthly, int installments,
                             BigDecimal total, String account, String bank, String firstName, String lastName,
                             String address, String place, String protocol, String category, String competition,
                             String academicYear, long applicationId) {}

    public List<Candidate> findCandidates(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT st.id AS stavka_id, st.prijava_id, p.broj_protokola,
                       CONCAT(st.prezime_studenta_snapshot, ' ', st.ime_studenta_snapshot) AS student,
                       kat.naziv AS kategorija, k.naziv AS konkurs, st.pozicija, st.ukupno_bodova,
                       s.broj_racuna, s.naziv_banke
                FROM rang_lista_stavke st
                JOIN rang_liste rl ON rl.id = st.rang_lista_id AND rl.tip_liste = 'KONACNA' AND rl.status = 'OBJAVLJENA'
                JOIN prijave p ON p.id = st.prijava_id
                JOIN studenti s ON s.id = p.student_id
                JOIN kategorije_stipendija kat ON kat.id = p.kategorija_id
                JOIN konkursi k ON k.id = p.konkurs_id
                WHERE st.status_stipendije = 'OSTVARIO'
                  AND NOT EXISTS (SELECT 1 FROM ugovori u WHERE u.prijava_id = st.prijava_id)
                ORDER BY k.id DESC, kat.naziv, st.pozicija
                """, row -> new Candidate(row.getLong("stavka_id"), row.getLong("prijava_id"),
                row.getString("broj_protokola"), row.getString("student"), row.getString("kategorija"),
                row.getString("konkurs"), row.getInt("pozicija"), row.getBigDecimal("ukupno_bodova"),
                row.getString("broj_racuna"), row.getString("naziv_banke")));
    }

    public Optional<Candidate> findCandidate(Connection connection, long itemId) throws SQLException {
        return findCandidates(connection).stream().filter(c -> c.itemId() == itemId).findFirst();
    }

    public long nextContractSequence(Connection connection) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT COALESCE(MAX(id), 0) + 1 AS naredni FROM ugovori",
                row -> row.getLong("naredni")).orElse(1L);
    }

    public List<Row> findRows(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT u.id, u.prijava_id, u.broj_ugovora, CONCAT(ko.prezime, ' ', ko.ime) AS student,
                       k.naziv AS konkurs, kat.naziv AS kategorija, u.mjesecni_iznos, u.broj_rata, u.ukupni_iznos,
                       u.datum_ugovora, u.datum_potpisivanja, u.status, u.pdf_datoteka_id
                FROM ugovori u
                JOIN prijave p ON p.id = u.prijava_id
                JOIN studenti s ON s.id = p.student_id
                JOIN korisnici ko ON ko.id = s.korisnik_id
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN kategorije_stipendija kat ON kat.id = p.kategorija_id
                ORDER BY u.id DESC
                """, row -> new Row(row.getLong("id"), row.getLong("prijava_id"), row.getString("broj_ugovora"),
                row.getString("student"), row.getString("konkurs"), row.getString("kategorija"),
                row.getBigDecimal("mjesecni_iznos"), row.getInt("broj_rata"), row.getBigDecimal("ukupni_iznos"),
                row.getObject("datum_ugovora", LocalDate.class), row.getObject("datum_potpisivanja", LocalDate.class),
                JdbcQueries.readEnum(row, "status", StatusUgovora.class), row.getObject("pdf_datoteka_id") != null));
    }

    public Optional<RenderData> findRenderData(Connection connection, long contractId) throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT u.broj_ugovora, u.datum_ugovora, u.mjesecni_iznos, u.broj_rata, u.ukupni_iznos,
                       u.broj_racuna_snapshot, u.naziv_banke_snapshot, u.prijava_id,
                       ko.ime, ko.prezime, s.adresa, s.mjesto, p.broj_protokola, kat.naziv AS kategorija,
                       k.naziv AS konkurs, k.akademska_godina
                FROM ugovori u
                JOIN prijave p ON p.id = u.prijava_id
                JOIN studenti s ON s.id = p.student_id
                JOIN korisnici ko ON ko.id = s.korisnik_id
                JOIN konkursi k ON k.id = p.konkurs_id
                JOIN kategorije_stipendija kat ON kat.id = p.kategorija_id
                WHERE u.id = ?
                """, row -> new RenderData(row.getString("broj_ugovora"), row.getObject("datum_ugovora", LocalDate.class),
                row.getBigDecimal("mjesecni_iznos"), row.getInt("broj_rata"), row.getBigDecimal("ukupni_iznos"),
                row.getString("broj_racuna_snapshot"), row.getString("naziv_banke_snapshot"), row.getString("ime"),
                row.getString("prezime"), row.getString("adresa"), row.getString("mjesto"),
                row.getString("broj_protokola"), row.getString("kategorija"), row.getString("konkurs"),
                row.getString("akademska_godina"), row.getLong("prijava_id")), contractId);
    }
}
