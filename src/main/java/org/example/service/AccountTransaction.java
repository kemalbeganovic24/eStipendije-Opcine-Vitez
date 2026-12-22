
package org.example.service;

import org.example.model.SessionUser;
import org.example.util.DatabaseConnection;
import org.example.util.ConnectionProvider;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Consumer;

final class AccountTransaction {

    enum Outcome { ROLLED_BACK, COMMITTED, UNKNOWN }

    private AccountTransaction() {}

    static <T> T run(Work<T> work) throws SQLException {
        return execute(work, null);
    }


    static <T> T runAuthorized(
            SessionUser actor,
            Work<T> work
    ) throws SQLException {
        return runAuthorized(
                actor,
                work,
                DatabaseConnection::getConnection
        );
    }

    static <T> T runAuthorized(
            SessionUser actor,
            Work<T> work,
            ConnectionProvider connectionProvider
    ) throws SQLException {
        Objects.requireNonNull(actor, "Sesija je obavezna.");
        Authorization.requireCurrentSession(actor);

        return execute(work, actor, connectionProvider);
    }



    private static <T> T execute(
            Work<T> work,
            SessionUser actor
    ) throws SQLException {
        return execute(work, actor, DatabaseConnection::getConnection);
    }

    static <T> T execute(
            Work<T> work,
            SessionUser actor,
            ConnectionProvider connectionProvider
    ) throws SQLException {
        return execute(work, actor, connectionProvider, outcome -> {});
    }

    static <T> T execute(Work<T> work, SessionUser actor, ConnectionProvider connectionProvider,
                         Consumer<Outcome> onCompletion) throws SQLException {
        Objects.requireNonNull(work, "Operacija je obavezna.");
        Objects.requireNonNull(
                connectionProvider,
                "ConnectionProvider je obavezan."
        );

        Outcome outcome = Outcome.UNKNOWN;
        try (Connection connection = connectionProvider.getConnection()) {
            connection.setAutoCommit(false);
            boolean commitAttempted = false;
            try {
                T result = work.execute(connection);

                if (actor != null) {
                    Authorization.requireCurrentSession(actor);
                }

                // Gubitak veze tokom COMMIT-a ne znači da je server odbacio upis.
                commitAttempted = true;
                connection.commit();
                outcome = Outcome.COMMITTED;
                return result;

            } catch (SQLException | RuntimeException exception) {
                try {
                    connection.rollback();
                    if (!commitAttempted) {
                        outcome = Outcome.ROLLED_BACK;
                    }
                } catch (SQLException | RuntimeException rollbackFailure) {
                    exception.addSuppressed(rollbackFailure);
                }

                throw exception;
            }
        } finally {
            onCompletion.accept(outcome);
        }
    }


    @FunctionalInterface
    interface Work<T> {
        T execute(Connection connection) throws SQLException;
    }
}
