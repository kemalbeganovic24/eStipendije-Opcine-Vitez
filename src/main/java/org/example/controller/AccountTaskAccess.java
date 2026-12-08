
package org.example.controller;

import org.example.model.SessionUser;
import org.example.util.Session;

final class AccountTaskAccess {

    private AccountTaskAccess() {
    }

    static void requireAllowed(
            SessionUser expected,
            boolean requiresSession
    ) {
        if (requiresSession) {
            if (!Session.isCurrent(expected)) {
                throw new SecurityException(
                        "Sesija više nije aktivna."
                );
            }
        } else if (Session.getCurrentUser() != null) {
            throw new SecurityException(
                    "Javna operacija više nije dozvoljena."
            );
        }
    }

    static boolean shouldReturnToLogin(
            boolean requiresSession,
            SessionUser actor,
            Throwable error
    ) {
        return requiresSession
                && actor != null
                && error instanceof
                org.example.service.SessionInvalidatedException
                && Session.getCurrentUser() == null;
    }

}
