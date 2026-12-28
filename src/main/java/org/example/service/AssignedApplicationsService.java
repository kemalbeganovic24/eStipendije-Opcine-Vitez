package org.example.service;

import org.example.dao.AssignedApplicationsDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.Objects;

/** VES-55: the reviewer ID always comes from the authenticated session, never from a filter. */
public final class AssignedApplicationsService {
    private final ConnectionProvider connections;
    private final AssignedApplicationsDao assignments = new AssignedApplicationsDao();

    public AssignedApplicationsService() {
        this(DatabaseConnection::getConnection);
    }

    AssignedApplicationsService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public AssignedApplications load(SessionUser actor) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.KOMISIJA) {
            throw Authorization.accessDenied();
        }
        return AccountTransaction.runAuthorized(actor, connection -> {
            ApplicationReviewAccess.requireActive(connection, actor);
            return new AssignedApplications(assignments.findReviewOverview(connection, actor.id()));
        }, connections);
    }
}
