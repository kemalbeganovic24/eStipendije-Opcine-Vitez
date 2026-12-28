package org.example.service;

import org.example.dao.AssignmentDao;
import org.example.dao.AuditDao;
import org.example.dao.CommitteeDao;
import org.example.dao.CompetitionDao;
import org.example.dao.UserDao;
import org.example.model.Assignment;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusKonkursa;
import org.example.model.StatusDodjele;
import org.example.model.StatusPrijave;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public final class AssignmentDistributionService {
    public record MemberLoad(long reviewerId, String name, int added, int total) {}
    public record Result(int assigned, List<MemberLoad> members) {
        public Result {
            members = List.copyOf(members);
        }
    }

    public record Overview(long submitted, long assigned, long pending, Map<Long, Long> memberLoads) {
        public Overview {
            memberLoads = Map.copyOf(memberLoads);
        }

        public long outsideDistribution() {
            return submitted - assigned - pending;
        }
    }

    private final CompetitionDao competitions = new CompetitionDao();
    private final AssignmentDao assignments = new AssignmentDao();
    private final CommitteeDao committee = new CommitteeDao();
    private final UserDao users = new UserDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;
    private final Random random;

    public AssignmentDistributionService() {
        this(DatabaseConnection::getConnection, null);
    }

    AssignmentDistributionService(ConnectionProvider connections, Random random) {
        this.connections = Objects.requireNonNull(connections);
        this.random = random;
    }

    /** Čitanje trenutnog stanja; odluka o raspodjeli i dalje se provjerava u transakciji upisa. */
    public Overview overview(SessionUser actor, long competitionId) throws SQLException {
        if (actor == null || actor.role() != Role.ADMIN) throw Authorization.accessDenied();
        if (competitionId <= 0) throw new IllegalArgumentException("Odaberite konkurs.");
        return AccountTransaction.runAuthorized(actor, connection -> {
            if (users.findById(connection, actor.id()).filter(account ->
                    account.role() == Role.ADMIN && account.user().isAktivan()).isEmpty()) {
                throw Authorization.accessDenied();
            }
            long submitted = 0;
            long assigned = 0;
            long pending = 0;
            var loads = new HashMap<Long, Long>();
            for (var group : assignments.distributionGroups(connection, competitionId)) {
                submitted += group.submitted();
                assigned += group.assigned();
                pending += group.pending();
                if (group.reviewerId() != null) loads.put(group.reviewerId(), group.assigned());
            }
            return new Overview(submitted, assigned, pending, loads);
        }, connections);
    }

    public Result distribute(SessionUser actor, long competitionId) throws SQLException {
        if (actor == null || actor.role() != Role.ADMIN) throw Authorization.accessDenied();
        if (competitionId <= 0) throw new IllegalArgumentException("Odaberite konkurs.");

        try {
            return AccountTransaction.runAuthorized(actor, connection -> {
                // I ostale izmjene konkursa/komisije koriste isto zaključavanje.
                var competition = competitions.findByIdForUpdate(connection, competitionId)
                        .orElseThrow(() -> new IllegalArgumentException("Konkurs ne postoji."));
                if (users.lockActiveAccount(connection, actor.id(), Role.ADMIN).isEmpty()) {
                    throw Authorization.accessDenied();
                }
                if (competition.getStatus() != StatusKonkursa.ZATVOREN) {
                    throw new IllegalArgumentException("Prijave se raspodjeljuju samo za zatvoren konkurs.");
                }

                var reviewers = committee.lockActiveReviewers(connection, competitionId);
                if (reviewers.isEmpty()) {
                    throw new IllegalArgumentException("Konkurs nema aktivnih članova komisije.");
                }
                var applications = assignments.lockApplications(connection, competitionId);
                var existing = assignments.lockAssignments(connection, competitionId);

                var loads = new LinkedHashMap<Long, Integer>();
                reviewers.forEach(reviewer -> loads.put(reviewer.id(), 0));
                var byApplication = new HashMap<Long, AssignmentDao.Existing>();
                existing.forEach(assignment -> byApplication.put(assignment.applicationId(), assignment));
                var pending = new ArrayList<Long>();
                for (var application : applications) {
                    var assignment = byApplication.get(application.id());
                    if (assignment == null) {
                        if (application.status() == StatusPrijave.PODNESENA) pending.add(application.id());
                    } else if (assignment.status() != StatusDodjele.OTKAZANA && application.status() != StatusPrijave.POVUCENA) {
                        loads.computeIfPresent(assignment.reviewerId(), (id, count) -> count + 1);
                    }
                }

                var plan = BalancedAssignmentPlanner.plan(pending, loads,
                        random == null ? ThreadLocalRandom.current() : random);
                var inserted = new ArrayList<Assignment>(plan.size());
                var added = new HashMap<Long, Integer>();
                for (var allocation : plan) {
                    inserted.add(new Assignment(allocation.applicationId(), allocation.reviewerId(), actor.id()));
                    added.merge(allocation.reviewerId(), 1, Integer::sum);
                }

                if (!inserted.isEmpty()) {
                    assignments.insertDistributed(connection, inserted);
                    audit.logDistributedAssignments(connection, inserted);
                }
                return new Result(inserted.size(), reviewers.stream().map(reviewer -> {
                    int count = added.getOrDefault(reviewer.id(), 0);
                    return new MemberLoad(reviewer.id(), reviewer.name(), count, loads.get(reviewer.id()) + count);
                }).toList());
            }, connections);
        } catch (SQLException exception) {
            if (exception.getErrorCode() == 1062 || "40001".equals(exception.getSQLState())
                    || exception.getErrorCode() == 1205) {
                throw new IllegalArgumentException("Raspodjela je u međuvremenu promijenjena ili je zauzeta. "
                        + "Pokušajte ponovo.", exception);
            }
            throw KonkursSqlErrors.translate(exception);
        }
    }
}
