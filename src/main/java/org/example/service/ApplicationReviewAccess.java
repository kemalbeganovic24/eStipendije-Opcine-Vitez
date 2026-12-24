package org.example.service;

import org.example.dao.AssignmentDao;
import org.example.dao.UserDao;
import org.example.model.Role;
import org.example.model.SessionUser;

import java.sql.Connection;
import java.sql.SQLException;

/** VES-138: samo aktivan administrator ili imenovani, dodijeljeni član komisije. */
final class ApplicationReviewAccess {
    private static final UserDao USERS = new UserDao();
    private static final AssignmentDao ASSIGNMENTS = new AssignmentDao();

    private ApplicationReviewAccess() {}

    static void requireRole(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA) {
            throw Authorization.accessDenied();
        }
    }

    static void requireActive(Connection connection, SessionUser actor) throws SQLException {
        requireRole(actor);
        if (USERS.lockActiveAccount(connection, actor.id(), actor.role()).isEmpty()) {
            throw Authorization.accessDenied();
        }
    }

    static void requireApplication(Connection connection, SessionUser actor, long applicationId) throws SQLException {
        requireActive(connection, actor);
        if (actor.role() == Role.KOMISIJA
                && !ASSIGNMENTS.lockReviewAccess(connection, applicationId, actor.id())) {
            throw Authorization.accessDenied();
        }
    }
}
