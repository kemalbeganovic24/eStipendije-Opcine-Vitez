
package org.example.controller;

import org.example.model.SessionUser;
import org.example.service.SessionService;

import java.sql.SQLException;
import java.util.Objects;

final class AccountTaskGuard {

    private final SessionService sessionService;

    AccountTaskGuard(SessionService sessionService) {
        this.sessionService = Objects.requireNonNull(
                sessionService,
                "SessionService je obavezan."
        );
    }

    void requireAllowed(
            SessionUser expected,
            boolean requiresSession
    ) throws SQLException {

        AccountTaskAccess.requireAllowed(
                expected,
                requiresSession
        );

        if (requiresSession) {
            SessionUser validated =
                    sessionService.requireValidSession();

            if (validated != expected) {
                throw new SecurityException(
                        "Sesija više nije aktivna."
                );
            }

            AccountTaskAccess.requireAllowed(expected, true);
        }
    }
}
