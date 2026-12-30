package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.ContractDao;
import org.example.dao.PaymentDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusUgovora;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Evidencija isplata po ratama za potpisane i aktivne ugovore (samo administrator). */
public final class PaymentService {
    private final PaymentDao payments = new PaymentDao();
    private final ContractDao contracts = new ContractDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;

    public PaymentService() {
        this(DatabaseConnection::getConnection);
    }

    PaymentService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public List<PaymentDao.Row> payments(SessionUser actor) throws SQLException {
        requireAdmin(actor);
        return AccountTransaction.runAuthorized(actor, payments::findAll, connections);
    }

    /** Pravi raspored rata: broj rata iz ugovora, mjesečno od zadanog datuma prve rate. */
    public int generateSchedule(SessionUser actor, long contractId, LocalDate firstDate) throws SQLException {
        requireAdmin(actor);
        if (firstDate == null) throw new IllegalArgumentException("Odaberite datum prve rate.");
        try {
            return AccountTransaction.runAuthorized(actor, c -> {
                var contract = contracts.findById(c, contractId)
                        .orElseThrow(() -> new IllegalArgumentException("Ugovor nije pronađen."));
                if (contract.getStatus() != StatusUgovora.POTPISAN && contract.getStatus() != StatusUgovora.AKTIVAN) {
                    throw new IllegalArgumentException("Rate se prave samo za potpisan ili aktivan ugovor.");
                }
                if (payments.countForContract(c, contractId) > 0) {
                    throw new IllegalArgumentException("Za ovaj ugovor su rate već napravljene.");
                }
                for (int number = 1; number <= contract.getBrojRata(); number++) {
                    payments.insert(c, contractId, number, contract.getMjesecniIznos(),
                            firstDate.plusMonths(number - 1L), actor.id());
                }
                audit.log(c, actor.id(), "INSERT", "isplate", contractId,
                        "Napravljen raspored od " + contract.getBrojRata() + " rata za ugovor "
                                + contract.getBrojUgovora() + ".");
                return contract.getBrojRata();
            }, connections);
        } catch (SQLException error) {
            throw KonkursSqlErrors.translate(error);
        }
    }

    public void markPaid(SessionUser actor, long paymentId, String reference) throws SQLException {
        requireAdmin(actor);
        String value = reference == null ? "" : reference.strip();
        if (value.isEmpty()) throw new IllegalArgumentException("Unesite referencu transakcije.");
        if (value.length() > 150) throw new IllegalArgumentException("Referenca može imati najviše 150 znakova.");
        try {
            AccountTransaction.runAuthorized(actor, c -> {
                if (!payments.markPaid(c, paymentId, value, actor.id())) {
                    throw new IllegalArgumentException("Rata je već isplaćena ili otkazana. Osvježite prikaz.");
                }
                audit.log(c, actor.id(), "STATUS_CHANGE", "isplate", paymentId, "Rata je isplaćena.");
                return null;
            }, connections);
        } catch (SQLException error) {
            if (error.getErrorCode() == 1062) {
                throw new IllegalArgumentException("Ta referenca transakcije već postoji kod druge rate.", error);
            }
            throw KonkursSqlErrors.translate(error);
        }
    }

    public void cancel(SessionUser actor, long paymentId) throws SQLException {
        requireAdmin(actor);
        AccountTransaction.runAuthorized(actor, c -> {
            if (!payments.cancel(c, paymentId, actor.id())) {
                throw new IllegalArgumentException("Rata je već isplaćena ili otkazana. Osvježite prikaz.");
            }
            audit.log(c, actor.id(), "STATUS_CHANGE", "isplate", paymentId, "Rata je otkazana.");
            return null;
        }, connections);
    }

    private static void requireAdmin(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN) throw Authorization.accessDenied();
    }
}
