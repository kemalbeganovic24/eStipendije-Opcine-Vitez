package org.example.service;

import org.example.dao.TieBreakDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Pregled pravila izjednačenja (samo čitanje) za administratora i komisiju. */
public final class TieBreakService {
    private final TieBreakDao rules = new TieBreakDao();
    private final ConnectionProvider connections;

    public TieBreakService() {
        this(DatabaseConnection::getConnection);
    }

    TieBreakService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public List<TieBreakDao.Competition> competitions(SessionUser actor) throws SQLException {
        requireAccess(actor);
        return AccountTransaction.runAuthorized(actor, rules::findCompetitions, connections);
    }

    public List<TieBreakDao.Rule> rules(SessionUser actor, long competitionId) throws SQLException {
        requireAccess(actor);
        return AccountTransaction.runAuthorized(actor, c -> rules.findRules(c, competitionId), connections);
    }

    private static void requireAccess(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA) throw Authorization.accessDenied();
    }
}
