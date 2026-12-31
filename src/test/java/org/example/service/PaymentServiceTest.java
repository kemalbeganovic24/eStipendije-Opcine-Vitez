package org.example.service;

import org.example.dao.PaymentDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusIsplate;
import org.example.model.StatusUgovora;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class PaymentServiceTest {
    private static final LocalDate FIRST_DATE = LocalDate.of(2028, 1, 31);
    private static final LocalDateTime PAID_AT = LocalDateTime.of(2028, 2, 1, 10, 15, 30);

    private Connection keeper;
    private PaymentService service;
    private SessionUser admin;

    // H2 nema MySQL funkciju UTC_TIMESTAMP(6).
    public static LocalDateTime utcTimestamp(int precision) {
        return PAID_AT;
    }

    @BeforeEach
    void setup() throws SQLException {
        String url = "jdbc:h2:mem:ves148_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        service = new PaymentService(() -> DriverManager.getConnection(url));
        admin = login(Role.ADMIN);
        try (var s = keeper.createStatement()) {
            s.execute("CREATE ALIAS UTC_TIMESTAMP FOR 'org.example.service.PaymentServiceTest.utcTimestamp'");
            s.execute("CREATE TABLE korisnici (id BIGINT PRIMARY KEY, ime VARCHAR, prezime VARCHAR)");
            s.execute("CREATE TABLE studenti (id BIGINT PRIMARY KEY, korisnik_id BIGINT)");
            s.execute("CREATE TABLE prijave (id BIGINT PRIMARY KEY, student_id BIGINT)");
            s.execute("INSERT INTO korisnici VALUES (2, 'Ana', 'Test')");
            s.execute("INSERT INTO studenti VALUES (3, 2)");
            s.execute("INSERT INTO prijave VALUES (4, 3)");
            s.execute("""
                    CREATE TABLE ugovori (
                        id BIGINT PRIMARY KEY, prijava_id BIGINT, rang_stavka_id BIGINT, sablon_id BIGINT,
                        broj_ugovora VARCHAR, broj_racuna_snapshot VARCHAR, naziv_banke_snapshot VARCHAR,
                        datum_ugovora DATE, datum_potpisivanja DATE, mjesecni_iznos DECIMAL(12,2),
                        broj_rata INT, ukupni_iznos DECIMAL(12,2), status VARCHAR, pdf_datoteka_id BIGINT,
                        kreirao_korisnik_id BIGINT, kreirano_at TIMESTAMP
                    )
                    """);
            s.execute("""
                    INSERT INTO ugovori (id, prijava_id, broj_ugovora, mjesecni_iznos, broj_rata, status)
                    VALUES (10, 4, 'UG-10', 175.25, 3, 'POTPISAN')
                    """);
            s.execute("""
                    CREATE TABLE isplate (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY, ugovor_id BIGINT REFERENCES ugovori(id),
                        broj_rate INT, iznos DECIMAL(12,2), planirano_za DATE, status VARCHAR,
                        isplaceno_at TIMESTAMP, referenca_transakcije VARCHAR(150) UNIQUE,
                        evidentirao_korisnik_id BIGINT NOT NULL, UNIQUE (ugovor_id, broj_rate)
                    )
                    """);
            s.execute("""
                    CREATE TABLE audit_log (
                        korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR, entitet_id BIGINT, opis VARCHAR
                    )
                    """);
        }
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @Test
    void signedContractKeepsMonthlyAmountAndReturnsToOriginalDayAfterFebruary() throws SQLException {
        assertEquals(3, service.generateSchedule(admin, 10, FIRST_DATE));

        var rows = service.payments(admin);
        assertEquals(List.of(1, 2, 3), rows.stream().map(PaymentDao.Row::number).toList());
        assertEquals(List.of(FIRST_DATE, LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 31)),
                rows.stream().map(PaymentDao.Row::planned).toList());
        for (var row : rows) {
            assertEquals(10, row.contractId());
            assertEquals(new BigDecimal("175.25"), row.amount());
            assertEquals(StatusIsplate.PLANIRANA, row.status());
            assertNull(row.paidAt());
            assertNull(row.reference());
        }
    }

    @Test
    void activeContractUsesItsOwnTermsAndCannotBeScheduledTwice() throws SQLException {
        try (var s = keeper.createStatement()) {
            s.execute("UPDATE ugovori SET status = 'AKTIVAN', broj_rata = 1, mjesecni_iznos = 220.50");
        }
        assertEquals(1, service.generateSchedule(admin, 10, FIRST_DATE));
        var original = service.payments(admin);
        assertEquals(1, original.size());
        assertEquals(new BigDecimal("220.50"), original.getFirst().amount());

        assertThrows(IllegalArgumentException.class, () -> service.generateSchedule(admin, 10, FIRST_DATE.plusDays(1)));
        assertEquals(original, service.payments(admin));
    }

    @ParameterizedTest
    @EnumSource(value = StatusUgovora.class, mode = EnumSource.Mode.EXCLUDE, names = {"POTPISAN", "AKTIVAN"})
    void rejectsIneligibleContract(StatusUgovora status) throws SQLException {
        try (var ps = keeper.prepareStatement("UPDATE ugovori SET status = ?")) {
            ps.setString(1, status.name());
            ps.executeUpdate();
        }
        assertThrows(IllegalArgumentException.class, () -> service.generateSchedule(admin, 10, FIRST_DATE));
        assertTrue(service.payments(admin).isEmpty());
    }

    @Test
    void scheduleRequiresExistingContractAndFirstDate() throws SQLException {
        assertThrows(IllegalArgumentException.class, () -> service.generateSchedule(admin, 99, FIRST_DATE));
        assertThrows(IllegalArgumentException.class, () -> service.generateSchedule(admin, 10, null));
        assertTrue(service.payments(admin).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = StatusIsplate.class, names = {"PLANIRANA", "DOSPJELA"})
    void recordsPaymentOnceAndPreservesOriginalTransaction(StatusIsplate status) throws SQLException {
        long id = firstInstallment(status);
        service.markPaid(admin, id, "  TX-148  ");
        var paid = service.payments(admin).getFirst();
        assertEquals(StatusIsplate.ISPLACENA, paid.status());
        assertEquals("TX-148", paid.reference());
        assertEquals(PAID_AT, paid.paidAt());

        assertThrows(IllegalArgumentException.class, () -> service.markPaid(admin, id, "TX-149"));
        assertThrows(IllegalArgumentException.class, () -> service.cancel(admin, id));
        assertEquals(paid, service.payments(admin).getFirst());
    }

    @ParameterizedTest
    @EnumSource(value = StatusIsplate.class, names = {"PLANIRANA", "DOSPJELA"})
    void cancelledInstallmentCannotBePaidOrCancelledAgain(StatusIsplate status) throws SQLException {
        long id = firstInstallment(status);
        service.cancel(admin, id);
        var cancelled = service.payments(admin).getFirst();
        assertEquals(StatusIsplate.OTKAZANA, cancelled.status());
        assertNull(cancelled.reference());
        assertNull(cancelled.paidAt());

        assertThrows(IllegalArgumentException.class, () -> service.markPaid(admin, id, "TX-148"));
        assertThrows(IllegalArgumentException.class, () -> service.cancel(admin, id));
        assertEquals(cancelled, service.payments(admin).getFirst());
    }

    @Test
    void sameReferenceCannotPayAnotherInstallment() throws SQLException {
        service.generateSchedule(admin, 10, FIRST_DATE);
        var rows = service.payments(admin);
        service.markPaid(admin, rows.getFirst().id(), "TX-148");
        var before = service.payments(admin);

        var error = assertThrows(SQLException.class, () -> service.markPaid(admin, rows.get(1).id(), " TX-148 "));
        assertEquals("23505", error.getSQLState()); // H2 UNIQUE
        assertEquals(before, service.payments(admin));
    }

    @Test
    void mysqlDuplicateReferenceRollsBackAndExplainsTheConflict() throws SQLException {
        var connection = mock(Connection.class);
        var update = mock(PreparedStatement.class);
        when(connection.prepareStatement(anyString())).thenReturn(update);
        var duplicate = new SQLException("Duplicate entry for key 'uq_isplate_transakcija'", "23000", 1062);
        when(update.executeUpdate()).thenThrow(duplicate);
        var mysql = new PaymentService(() -> connection);

        var error = assertThrows(IllegalArgumentException.class, () -> mysql.markPaid(admin, 2, "TX-148"));
        assertEquals("Ta referenca transakcije već postoji kod druge rate.", error.getMessage());
        assertSame(duplicate, error.getCause());
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void rejectsMissingReference(String reference) throws SQLException {
        long id = firstInstallment(StatusIsplate.PLANIRANA);
        assertThrows(IllegalArgumentException.class, () -> service.markPaid(admin, id, reference));
        assertEquals(StatusIsplate.PLANIRANA, service.payments(admin).getFirst().status());
    }

    @Test
    void failureOnSecondInstallmentLeavesNoScheduleAndAllowsRetry() throws SQLException {
        try (var statement = keeper.createStatement()) {
            statement.execute("ALTER TABLE isplate ADD CONSTRAINT test_limit CHECK (broj_rate <> 2)");
            assertThrows(SQLException.class, () -> service.generateSchedule(admin, 10, FIRST_DATE));
            assertTrue(service.payments(admin).isEmpty());
            try (var rows = statement.executeQuery("SELECT COUNT(*) FROM audit_log")) {
                assertTrue(rows.next());
                assertEquals(0, rows.getInt(1));
            }
            statement.execute("ALTER TABLE isplate DROP CONSTRAINT test_limit");
        }
        assertEquals(3, service.generateSchedule(admin, 10, FIRST_DATE));
    }

    @Test
    void failedAuditUndoesCancellationAndPaymentIncludingTransactionReference() throws SQLException {
        long id = firstInstallment(StatusIsplate.DOSPJELA);
        var before = service.payments(admin);
        try (var statement = keeper.createStatement()) {
            statement.execute("ALTER TABLE audit_log ADD CHECK (akcija <> 'STATUS_CHANGE')");
        }
        assertThrows(SQLException.class, () -> service.cancel(admin, id));
        assertEquals(before, service.payments(admin));
        assertThrows(SQLException.class, () -> service.markPaid(admin, id, "REF-164"));
        assertEquals(before, service.payments(admin));
    }

    @Test
    void referenceLimitAppliesAfterTrimming() throws SQLException {
        long id = firstInstallment(StatusIsplate.PLANIRANA);
        String reference = "A".repeat(150);
        assertThrows(IllegalArgumentException.class, () -> service.markPaid(admin, id, reference + "B"));
        service.markPaid(admin, id, " " + reference + " ");
        assertEquals(reference, service.payments(admin).getFirst().reference());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"STUDENT", "KOMISIJA"})
    void nonAdminsCannotReadOrChangePayments(Role role) {
        assertAccessDenied(login(role));
    }

    @Test
    void loggedOutOrReplacedAdminSessionCannotAccessPayments() {
        Session.clear();
        assertAccessDenied(admin);
        login(Role.ADMIN);
        assertAccessDenied(admin);
    }

    private void assertAccessDenied(SessionUser actor) {
        assertThrows(SecurityException.class, () -> service.payments(actor));
        assertThrows(SecurityException.class, () -> service.generateSchedule(actor, 10, FIRST_DATE));
        assertThrows(SecurityException.class, () -> service.markPaid(actor, 1, "TX-148"));
        assertThrows(SecurityException.class, () -> service.cancel(actor, 1));
    }

    private long firstInstallment(StatusIsplate status) throws SQLException {
        service.generateSchedule(admin, 10, FIRST_DATE);
        long id = service.payments(admin).getFirst().id();
        if (status == StatusIsplate.DOSPJELA) {
            try (var ps = keeper.prepareStatement("UPDATE isplate SET status = 'DOSPJELA' WHERE id = ?")) {
                ps.setLong(1, id);
                assertEquals(1, ps.executeUpdate());
            }
        }
        return id;
    }

    private static SessionUser login(Role role) {
        User user = new User();
        user.setId(7L);
        user.setKorisnickoIme("test");
        user.setIme("Test");
        user.setPrezime("Korisnik");
        Session.setCurrentUser(new AuthUser(user, role));
        return Session.getCurrentUser();
    }
}
