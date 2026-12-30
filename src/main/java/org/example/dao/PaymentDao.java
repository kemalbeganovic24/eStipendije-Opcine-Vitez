package org.example.dao;

import org.example.model.StatusIsplate;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Evidencija isplata po ratama (isplate). */
public final class PaymentDao {

    public record Row(long id, long contractId, String contractNumber, String student, int number,
                      BigDecimal amount, LocalDate planned, StatusIsplate status, LocalDateTime paidAt,
                      String reference) {}

    public int countForContract(Connection connection, long contractId) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT COUNT(*) AS broj FROM isplate WHERE ugovor_id = ?",
                row -> row.getInt("broj"), contractId).orElse(0);
    }

    public long insert(Connection connection, long contractId, int number, BigDecimal amount, LocalDate planned,
                       long userId) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO isplate (ugovor_id, broj_rate, iznos, planirano_za, status, evidentirao_korisnik_id)
                VALUES (?, ?, ?, ?, 'PLANIRANA', ?)
                """, contractId, number, amount, planned, userId);
    }

    public boolean markPaid(Connection connection, long id, String reference, long userId) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE isplate SET status = 'ISPLACENA', isplaceno_at = UTC_TIMESTAMP(6),
                                   referenca_transakcije = ?, evidentirao_korisnik_id = ?
                WHERE id = ? AND status IN ('PLANIRANA', 'DOSPJELA')
                """, reference, userId, id);
    }

    public boolean cancel(Connection connection, long id, long userId) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE isplate SET status = 'OTKAZANA', evidentirao_korisnik_id = ?
                WHERE id = ? AND status IN ('PLANIRANA', 'DOSPJELA')
                """, userId, id);
    }

    public List<Row> findAll(Connection connection) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT i.id, i.ugovor_id, u.broj_ugovora, CONCAT(ko.prezime, ' ', ko.ime) AS student, i.broj_rate,
                       i.iznos, i.planirano_za, i.status, i.isplaceno_at, i.referenca_transakcije
                FROM isplate i
                JOIN ugovori u ON u.id = i.ugovor_id
                JOIN prijave p ON p.id = u.prijava_id
                JOIN studenti s ON s.id = p.student_id
                JOIN korisnici ko ON ko.id = s.korisnik_id
                ORDER BY i.planirano_za, u.id, i.broj_rate
                """, row -> new Row(row.getLong("id"), row.getLong("ugovor_id"), row.getString("broj_ugovora"),
                row.getString("student"), row.getInt("broj_rate"), row.getBigDecimal("iznos"),
                row.getObject("planirano_za", LocalDate.class), JdbcQueries.readEnum(row, "status", StatusIsplate.class),
                row.getObject("isplaceno_at", LocalDateTime.class), row.getString("referenca_transakcije")));
    }
}
