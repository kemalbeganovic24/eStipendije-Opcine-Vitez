
package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.dao.CompetitionDao;
import org.example.model.Konkurs;
import org.example.dao.UserDao;
import org.example.model.Application;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

public class ApplicationListService {

    private final ApplicationDao applications = new ApplicationDao();
    private final UserDao users = new UserDao();

    public List<Application> findFiltered(
            SessionUser actor,
            Long competitionId,
            StatusPrijave status,
            String search
    ) throws SQLException {

        Objects.requireNonNull(actor, "Sesija je obavezna.");

        Authorization.requireCurrentSession(actor);

        if (actor.role() != Role.ADMIN) {
            throw new SecurityException(
                    "Samo administrator može pregledati sve prijave."
            );
        }

        if (competitionId != null && competitionId <= 0) {
            throw new IllegalArgumentException(
                    "ID konkursa mora biti pozitivan."
            );
        }

        return AccountTransaction.runAuthorized(actor, connection -> {

            if (users.lockActiveAccount(
                    connection, actor.id(), Role.ADMIN
            ).isEmpty()) {
                throw new SecurityException(
                        "Administratorski račun nije aktivan."
                );
            }

            return applications.findFiltered(
                    connection,
                    competitionId,
                    status,
                    search
            );
        });
    }

    public List<Application> findAssignedFiltered(SessionUser actor, Long competitionId,
            StatusPrijave status, String search) throws SQLException {
        requireCommittee(actor);
        if (competitionId != null && competitionId <= 0) {
            throw new IllegalArgumentException("ID konkursa mora biti pozitivan.");
        }
        return AccountTransaction.runAuthorized(actor, c -> {
            ApplicationReviewAccess.requireActive(c, actor);
            return applications.findAssignedFiltered(c, actor.id(), competitionId, status, search);
        });
    }

    public List<Konkurs> listAssignedCompetitions(SessionUser actor) throws SQLException {
        requireCommittee(actor);
        return AccountTransaction.runAuthorized(actor, c -> {
            ApplicationReviewAccess.requireActive(c, actor);
            return new CompetitionDao().findAssignedCompetitions(c, actor.id());
        });
    }

    private static void requireCommittee(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.KOMISIJA) throw Authorization.accessDenied();
    }
}
