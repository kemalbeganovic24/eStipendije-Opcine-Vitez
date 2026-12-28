package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.model.StatusPrijave;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;

/** Central validation of application status transitions (VES-53). */
public final class ApplicationStatusService {
    private ApplicationStatusService() {
    }

    public static Set<StatusPrijave> allowedTransitions(StatusPrijave from) {
        return from == null ? Set.of() : from.allowedTransitions();
    }

    public static boolean canTransition(StatusPrijave from, StatusPrijave to) {
        return from != null && from.canTransitionTo(to);
    }

    public static void requireTransition(StatusPrijave from, StatusPrijave to) {
        if (!canTransition(from, to)) {
            throw new IllegalArgumentException("Nije dozvoljen prelaz statusa prijave: "
                    + from + " -> " + to + ".");
        }
    }

    /**
     * Internal compare-and-set, using the caller's transaction.
     * The calling workflow must check authorization, deadlines and business
     * prerequisites, and record the corresponding audit event.
     */
    static void transition(Connection connection, ApplicationDao applications, long applicationId,
                           StatusPrijave from, StatusPrijave to) throws SQLException {
        if (applicationId <= 0) {
            throw new IllegalArgumentException("Neispravan ID prijave.");
        }
        requireTransition(from, to);
        if (!applications.updateStatus(connection, applicationId, from, to)) {
            throw new IllegalArgumentException("Status prijave je u međuvremenu promijenjen ili prijava ne postoji. Osvježite prikaz.");
        }
    }
}
