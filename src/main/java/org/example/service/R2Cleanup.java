package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.DocumentDao;
import org.example.service.AccountTransaction.Outcome;
import org.example.util.ConnectionProvider;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.function.Consumer;

/** Obrada R2 objekata tek nakon završetka transakcije nacrta. */
final class R2Cleanup {
    record Candidate(String key, Long pdfId) {}

    private static final System.Logger LOG = System.getLogger(R2Cleanup.class.getName());
    private final ConnectionProvider connections;
    private final DocumentDao documents;
    private final AuditDao audit;
    private final long userId;

    R2Cleanup(ConnectionProvider connections, DocumentDao documents, AuditDao audit, long userId) {
        this.connections = connections;
        this.documents = documents;
        this.audit = audit;
        this.userId = userId;
    }

    void finish(Outcome outcome, List<Candidate> uploaded, List<Candidate> detached, Consumer<String> delete) {
        if (outcome == Outcome.UNKNOWN) {
            uploaded.forEach(file -> reportUnknown(file, "Nepoznat ishod upisa. Provjerite R2 objekt"));
            detached.forEach(file -> reportUnknown(file, "Nepoznat ishod uklanjanja. Provjerite R2 objekt"));
            return;
        }
        boolean rollback = outcome == Outcome.ROLLED_BACK;
        for (Candidate file : rollback ? uploaded : detached) {
            try {
                deleteIfUnused(file, rollback, delete);
            } catch (SQLException | RuntimeException failure) {
                // Greška čišćenja ne smije prikriti izvorni uzrok niti poništiti potvrđeni nacrt.
                warn(file, "Provjerite stanje R2 objekta i audit zapis (" + failure.getClass().getSimpleName() + ")");
            }
        }
    }

    private void reportUnknown(Candidate file, String message) {
        warn(file, message);
        try (Connection c = connections.getConnection()) {
            log(c, file, "OTHER", message);
            if (!c.getAutoCommit()) {
                c.commit();
            }
        } catch (SQLException | RuntimeException failure) {
            warn(file, "Nije moguće evidentirati nepoznat ishod u bazi");
        }
    }

    private void deleteIfUnused(Candidate file, boolean rollback, Consumer<String> delete) throws SQLException {
        String reason = rollback ? "Poništen upis nakon slanja PDF-a" : "Uklonjen prilog iz nacrta";
        try (Connection c = connections.getConnection()) {
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            c.setAutoCommit(false);
            try {
                // Sačuvaj trag i ako veza pukne nakon zahtjeva prema R2.
                log(c, file, "OTHER", reason + ". Zatraženo brisanje iz R2");
                c.commit();

                // Zaključavanje ključa obuhvata posljednju provjeru i poziv prema R2.
                if (documents.isStorageKeyReferencedForUpdate(c, file.key())) {
                    log(c, file, "OTHER", "R2 objekt sačuvan jer postoji referenca");
                } else {
                    deleteAndLog(c, file, delete);
                }
                c.commit();
            } catch (SQLException | RuntimeException failure) {
                try {
                    c.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    private void deleteAndLog(Connection c, Candidate file, Consumer<String> delete) throws SQLException {
        try {
            delete.accept(file.key());
        } catch (RuntimeException failure) {
            warn(file, "Brisanje iz R2 nije potvrđeno");
            log(c, file, "OTHER", "Brisanje iz R2 nije potvrđeno. Potrebna provjera");
            return;
        }
        log(c, file, "DELETE", "Obrisan R2 objekt bez referenci");
    }

    private void log(Connection c, Candidate file, String action, String message) throws SQLException {
        audit.log(c, userId, action, "r2_objekti", file.pdfId(), message + " " + file.key());
    }

    private static void warn(Candidate file, String message) {
        LOG.log(System.Logger.Level.WARNING, message + " " + file.key());
    }
}
