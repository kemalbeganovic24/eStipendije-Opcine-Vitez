package org.example.service;

import org.example.dao.BackupDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusBackupa;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Izvoz podataka u fajl i evidencija zadatka u backup_evidencija (samo administrator). */
public final class BackupService {
    private final BackupDao backups = new BackupDao();
    private final ConnectionProvider connections;

    public BackupService() {
        this(DatabaseConnection::getConnection);
    }

    BackupService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public List<BackupDao.Row> history(SessionUser actor) throws SQLException {
        requireAdmin(actor);
        return AccountTransaction.runAuthorized(actor, backups::findAll, connections);
    }

    /** Vraća veličinu napravljenog fajla. Svaki ishod se upisuje u evidenciju. */
    public long run(SessionUser actor, Path target) throws SQLException {
        requireAdmin(actor);
        Objects.requireNonNull(target, "Odredište je obavezno.");
        long id = AccountTransaction.runAuthorized(actor, c -> backups.insertStarted(c, actor.id()), connections);
        String fileName = target.getFileName().toString();
        try (Connection reader = connections.getConnection()) {
            DatabaseExport.write(reader, target);
            long size = Files.size(target);
            AccountTransaction.runAuthorized(actor,
                    c -> backups.finish(c, id, StatusBackupa.USPJESNO, fileName, size, null), connections);
            return size;
        } catch (SQLException | IOException | RuntimeException error) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // Nepotpun fajl se ne može obrisati: evidencija ga ipak vodi kao neuspješan.
            }
            String note = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            String shortNote = note.length() > 500 ? note.substring(0, 500) : note;
            AccountTransaction.runAuthorized(actor,
                    c -> backups.finish(c, id, StatusBackupa.NEUSPJESNO, null, null, shortNote), connections);
            throw new IllegalStateException("Backup nije uspio: " + shortNote, error);
        }
    }

    private static void requireAdmin(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN) throw Authorization.accessDenied();
    }
}
