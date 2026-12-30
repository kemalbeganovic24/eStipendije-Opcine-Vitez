package org.example.dao;

import org.example.service.Ranking.Candidate;
import org.example.service.Ranking.TieBreaker;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public final class RankingDao {
    public List<Candidate> findCandidates(Connection c, long categoryId) throws SQLException {
        return JdbcQueries.findAll(c, """
                SELECT p.id, p.prosjek_ocjena_snapshot, p.godina_studija_snapshot, p.vrijeme_zaprimanja,
                       k.ime, k.prezime,
                       (SELECT COALESCE(SUM(b.konacni_bodovi), 0) FROM bodovi_prijave b WHERE b.prijava_id = p.id) AS ukupno
                FROM prijave p
                JOIN studenti s ON s.id = p.student_id
                JOIN korisnici k ON k.id = s.korisnik_id
                WHERE p.kategorija_id = ? AND p.status IN ('PROVJERENA', 'BODOVANA', 'NA_RANG_LISTI')
                  AND EXISTS (SELECT 1 FROM bodovi_prijave b WHERE b.prijava_id = p.id)
                ORDER BY p.id
                """, row -> new Candidate(row.getLong("id"), row.getBigDecimal("ukupno"),
                row.getBigDecimal("prosjek_ocjena_snapshot"), null,
                row.getObject("godina_studija_snapshot", Integer.class),
                row.getObject("vrijeme_zaprimanja", LocalDateTime.class),
                row.getString("ime"), row.getString("prezime")), categoryId);
    }

    public List<TieBreaker> findTieBreakers(Connection c, long competitionId, long categoryId) throws SQLException {
        var own = JdbcQueries.findAll(c, """
                SELECT pravilo FROM pravila_izjednacenja WHERE konkurs_id = ? AND kategorija_id = ? ORDER BY prioritet
                """, row -> TieBreaker.valueOf(row.getString("pravilo")), competitionId, categoryId);
        if (!own.isEmpty()) {
            return own;
        }
        return JdbcQueries.findAll(c, """
                SELECT pravilo FROM pravila_izjednacenja WHERE konkurs_id = ? AND kategorija_id IS NULL ORDER BY prioritet
                """, row -> TieBreaker.valueOf(row.getString("pravilo")), competitionId);
    }

    public int nextVersion(Connection c, long categoryId) throws SQLException {
        return JdbcQueries.findOne(c, "SELECT COALESCE(MAX(verzija_broj), 0) + 1 FROM rang_liste WHERE kategorija_id = ?",
                row -> row.getInt(1), categoryId).orElse(1);
    }

    public long insertList(Connection c, long categoryId, int version, String type, long creatorId) throws SQLException {
        return JdbcQueries.insert(c, """
                INSERT INTO rang_liste (kategorija_id, verzija_broj, tip_liste, kreirao_korisnik_id)
                VALUES (?, ?, ?, ?)
                """, categoryId, version, type, creatorId);
    }

    /** Potvrda nacrta; ostala pravila (ko smije, prazna lista) provodi baza. */
    public boolean confirm(Connection c, long listId, long userId) throws SQLException {
        return JdbcQueries.modify(c, """
                UPDATE rang_liste SET status = 'POTVRDJENA', potvrdio_korisnik_id = ?
                WHERE id = ? AND status = 'NACRT'
                """, userId, listId);
    }

    /** Objava potvrđene liste; datum objave postavlja baza. */
    public boolean publish(Connection c, long listId, long userId) throws SQLException {
        return JdbcQueries.modify(c, """
                UPDATE rang_liste SET status = 'OBJAVLJENA', objavio_korisnik_id = ?
                WHERE id = ? AND status = 'POTVRDJENA'
                """, userId, listId);
    }

    public long insertItem(Connection c, long listId, long applicationId, int position, BigDecimal total,
                           Candidate candidate, String status, String tieBreaker) throws SQLException {
        return JdbcQueries.insert(c, """
                INSERT INTO rang_lista_stavke (rang_lista_id, prijava_id, pozicija, ukupno_bodova,
                    ime_studenta_snapshot, prezime_studenta_snapshot, prosjek_snapshot, prihod_po_clanu_snapshot,
                    godina_studija_snapshot, vrijeme_zaprimanja_snapshot, status_stipendije, primijenjen_tie_breaker)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, listId, applicationId, position, total, candidate.firstName(), candidate.lastName(),
                candidate.average(), candidate.incomePerMember(), candidate.studyYear(), candidate.received(),
                status, tieBreaker);
    }

    public record ListInfo(long id, int version, String type, String status, LocalDateTime createdAt) {}

    public record Row(int position, String firstName, String lastName, BigDecimal total, BigDecimal average,
                      BigDecimal incomePerMember, Integer studyYear, String status, String tieBreaker,
                      String protocol, String faculty) {}

    public List<ListInfo> findLists(Connection c, long categoryId) throws SQLException {
        return JdbcQueries.findAll(c, """
                SELECT id, verzija_broj, tip_liste, status, kreirano_at FROM rang_liste
                WHERE kategorija_id = ? ORDER BY verzija_broj DESC
                """, row -> new ListInfo(row.getLong("id"), row.getInt("verzija_broj"), row.getString("tip_liste"),
                row.getString("status"), row.getObject("kreirano_at", LocalDateTime.class)), categoryId);
    }

    public List<Row> findItems(Connection c, long listId) throws SQLException {
        return JdbcQueries.findAll(c, """
                SELECT s.pozicija, s.ime_studenta_snapshot, s.prezime_studenta_snapshot, s.ukupno_bodova,
                       s.prosjek_snapshot, s.prihod_po_clanu_snapshot, s.godina_studija_snapshot,
                       s.status_stipendije, s.primijenjen_tie_breaker, p.broj_protokola, p.fakultet_snapshot
                FROM rang_lista_stavke s JOIN prijave p ON p.id = s.prijava_id
                WHERE s.rang_lista_id = ? ORDER BY s.pozicija
                """, row -> new Row(row.getInt("pozicija"), row.getString("ime_studenta_snapshot"),
                row.getString("prezime_studenta_snapshot"), row.getBigDecimal("ukupno_bodova"),
                row.getBigDecimal("prosjek_snapshot"), row.getBigDecimal("prihod_po_clanu_snapshot"),
                row.getObject("godina_studija_snapshot", Integer.class), row.getString("status_stipendije"),
                row.getString("primijenjen_tie_breaker"), row.getString("broj_protokola"),
                row.getString("fakultet_snapshot")), listId);
    }
}
