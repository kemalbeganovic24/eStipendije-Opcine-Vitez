package org.example.service;

import org.example.dao.AuditLogDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Pregled audit loga samo za administratora. */
public final class AuditLogService {
    public static final int LIMIT = 500;
    private final AuditLogDao audit = new AuditLogDao();
    private final ConnectionProvider connections;

    public AuditLogService() {
        this(DatabaseConnection::getConnection);
    }

    AuditLogService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public List<AuditLogDao.Row> find(SessionUser actor, AuditLogDao.Filter filter) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN) throw Authorization.accessDenied();
        if (filter.fromUtc() != null && filter.toUtc() != null && filter.fromUtc().isAfter(filter.toUtc())) {
            throw new IllegalArgumentException("Datum \"od\" ne smije biti poslije datuma \"do\".");
        }
        return AccountTransaction.runAuthorized(actor, c -> audit.find(c, filter, LIMIT), connections);
    }
}
