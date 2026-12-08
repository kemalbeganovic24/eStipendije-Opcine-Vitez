
package org.example.service;

import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.SessionUser;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import org.example.util.Session;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

public final class SessionService {

    private final UserDao userDao;
    private final ConnectionProvider connectionProvider;

    public SessionService() {
        this(new UserDao(), DatabaseConnection::getConnection);
    }

    public SessionService(
            UserDao userDao,
            ConnectionProvider connectionProvider
    ) {
        this.userDao = Objects.requireNonNull(userDao);
        this.connectionProvider = Objects.requireNonNull(connectionProvider);
    }

    public SessionUser requireValidSession() throws SQLException {
        SessionUser expected = Session.getCurrentUser();

        if (expected == null) {
            throw Authorization.accessDenied();
        }

        Optional<AuthUser> found;

        try (Connection connection = connectionProvider.getConnection()) {
            found = userDao.findById(connection, expected.id());
        }

        if (!Session.isCurrent(expected)) {
            throw Authorization.accessDenied();
        }


        if (found.isEmpty()
                || !found.get().user().isAktivan()
                || found.get().role() != expected.role()) {

            boolean invalidated = Session.clearIfCurrent(expected);

            if (invalidated) {
                throw new SessionInvalidatedException();
            }
            throw Authorization.accessDenied();
        }

        return expected;
    }


}
