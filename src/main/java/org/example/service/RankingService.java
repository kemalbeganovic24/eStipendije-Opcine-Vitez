package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.CategoryDao;
import org.example.dao.CompetitionDao;
import org.example.dao.CommitteeWorkDao;
import org.example.dao.HouseholdDao;
import org.example.dao.RankingDao;
import org.example.dao.RankingDao.ListInfo;
import org.example.dao.RankingDao.Row;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.service.Ranking.Candidate;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** VES-61: generisanje rang-liste (NACRT) za jednu kategoriju. */
public class RankingService {
    public enum ListType { PRELIMINARNA, KONACNA }

    public record Generated(long listId, int version, List<Ranking.Entry> entries, long quota) {}

    private final CategoryDao categories = new CategoryDao();
    private final CompetitionDao competitions = new CompetitionDao();
    private final RankingDao rankings = new RankingDao();
    private final HouseholdDao households = new HouseholdDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;

    public RankingService() {
        this(DatabaseConnection::getConnection);
    }

    RankingService(ConnectionProvider connections) {
        this.connections = connections;
    }

    /** Svako generisanje pravi novu verziju liste; stare verzije ostaju netaknute. */
    public Generated generate(SessionUser actor, long categoryId, ListType type) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA) {
            throw Authorization.accessDenied();
        }
        return AccountTransaction.runAuthorized(actor, c -> {
            var category = categories.findById(c, categoryId)
                    .orElseThrow(() -> new IllegalArgumentException("Kategorija ne postoji."));
            if (actor.role() == Role.KOMISIJA) {
                var competition = competitions.findByIdForUpdate(c, category.getKonkursId())
                        .orElseThrow(Authorization::accessDenied);
                ApplicationReviewAccess.requireActive(c, actor);
                if (!new CommitteeWorkDao().lockMembership(c, competition.getId(), actor.id())) {
                    throw Authorization.accessDenied();
                }
                if (!CommitteeWorkPolicy.canGenerateRanking(competition.getStatus())) {
                    throw new IllegalArgumentException("Rang-lista se može generisati za zatvoren ili objavljen konkurs.");
                }
            }
            List<Candidate> candidates = new ArrayList<>();
            for (Candidate found : rankings.findCandidates(c, categoryId)) {
                var members = households.findByApplication(c, found.applicationId());
                var income = members.isEmpty() ? null : ScoringService.incomePerMember(members);
                candidates.add(new Candidate(found.applicationId(), found.total(), found.average(), income,
                        found.studyYear(), found.received(), found.firstName(), found.lastName()));
            }
            if (candidates.isEmpty()) {
                throw new IllegalArgumentException("Nema bodovanih prijava u ovoj kategoriji.");
            }
            var entries = Ranking.rank(candidates,
                    rankings.findTieBreakers(c, category.getKonkursId(), categoryId));
            long quota = category.getKvotaStipendija() == null ? 0 : category.getKvotaStipendija();
            int version = rankings.nextVersion(c, categoryId);
            long listId = rankings.insertList(c, categoryId, version, type.name(), actor.id());
            for (var entry : entries) {
                String status = entry.position() <= quota ? "OSTVARIO" : "ISPOD_CRTE";
                rankings.insertItem(c, listId, entry.candidate().applicationId(), entry.position(),
                        entry.candidate().total(), entry.candidate(), status,
                        entry.appliedTieBreaker() == null ? null : entry.appliedTieBreaker().name());
            }
            audit.log(c, actor.id(), "INSERT", "rang_liste", listId,
                    "Generisana rang-lista " + type + " v" + version + " za kategoriju " + categoryId);
            return new Generated(listId, version, entries, quota);
        }, connections);
    }

    /** Potvrda nacrta liste (samo administrator). Potvrđena lista se više ne mijenja. */
    public void confirm(SessionUser actor, long listId) throws SQLException {
        requireAdmin(actor);
        AccountTransaction.runAuthorized(actor, c -> {
            if (!rankings.confirm(c, listId, actor.id())) {
                throw new IllegalArgumentException("Potvrditi se može samo lista u statusu nacrta. Osvježite prikaz.");
            }
            audit.log(c, actor.id(), "STATUS_CHANGE", "rang_liste", listId, "Rang-lista potvrđena.");
            return null;
        }, connections);
    }

    /** Objava potvrđene liste (samo administrator). Objavljena lista je trajni snapshot. */
    public void publish(SessionUser actor, long listId) throws SQLException {
        requireAdmin(actor);
        AccountTransaction.runAuthorized(actor, c -> {
            if (!rankings.publish(c, listId, actor.id())) {
                throw new IllegalArgumentException("Objaviti se može samo potvrđena lista. Osvježite prikaz.");
            }
            return null;
        }, connections);
    }

    private static void requireAdmin(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN) {
            throw Authorization.accessDenied();
        }
    }

    // ------------------------------------------------------------ čitanje za ekran (VES-62)

    public List<Konkurs> competitions(SessionUser actor) throws SQLException {
        requireStaff(actor);
        return AccountTransaction.runAuthorized(actor, c -> actor.role() == Role.ADMIN
                ? competitions.findAll(c) : competitions.findAssignedCompetitions(c, actor.id()), connections);
    }

    public List<Kategorija> categories(SessionUser actor, long competitionId) throws SQLException {
        requireStaff(actor);
        return AccountTransaction.runAuthorized(actor,
                c -> categories.findByCompetitionId(c, competitionId), connections);
    }

    public List<ListInfo> versions(SessionUser actor, long categoryId) throws SQLException {
        requireStaff(actor);
        return AccountTransaction.runAuthorized(actor, c -> rankings.findLists(c, categoryId), connections);
    }

    public List<Row> items(SessionUser actor, long listId) throws SQLException {
        requireStaff(actor);
        return AccountTransaction.runAuthorized(actor, c -> rankings.findItems(c, listId), connections);
    }

    private static void requireStaff(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA) {
            throw Authorization.accessDenied();
        }
    }
}
