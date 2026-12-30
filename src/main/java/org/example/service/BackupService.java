package org.example.service;

import org.example.dao.BackupDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusBackupa;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
        String fileName = target.getFileName().toString();
        long id = AccountTransaction.runAuthorized(actor, c -> backups.insertStarted(c, actor.id()), connections);
        Path temporary = null;
        try {
            // Zamjena u istom direktoriju tek kada je cijela arhiva zapisana i zatvorena.
            temporary = Files.createTempFile(target.toAbsolutePath().getParent(), ".backup-", ".tmp");
            try (Connection reader = connections.getConnection()) {
                DatabaseExport.write(reader, temporary);
            }
            long size = Files.size(temporary);
            Path archive = temporary;
            return AccountTransaction.runAuthorized(actor, c -> {
                if (!backups.finish(c, id, StatusBackupa.USPJESNO, fileName, size, null)) {
                    throw new SQLException("Backup više nije u toku.");
                }
                try {
                    Files.move(archive, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException error) {
                    throw new UncheckedIOException(error);
                }
                return size;
            }, connections);
        } catch (SQLException | IOException | RuntimeException error) {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanup) {
                    error.addSuppressed(cleanup);
                }
            }
            String note = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            String shortNote = note.length() > 500 ? note.substring(0, 500) : note;
            try {
                AccountTransaction.runAuthorized(actor,
                        c -> backups.finish(c, id, StatusBackupa.NEUSPJESNO, null, null, shortNote), connections);
            } catch (SQLException | RuntimeException loggingError) {
                error.addSuppressed(loggingError);
            }
            throw new IllegalStateException("Backup nije uspio: " + shortNote, error);
        }
    }

    private static void requireAdmin(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN) throw Authorization.accessDenied();
    }
}
