package org.example.service;

import org.example.dao.*;
import org.example.model.*;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** VES-105: read-only configuration, scoped to the committee member's active appointments. */
public final class CommitteeCompetitionService {
    public record Details(Konkurs competition, List<Kategorija> categories, List<Kriterij> criteria,
                          List<SkalaInterval> scales, List<RequiredDocument> requirements,
                          List<KomisijaClan> committee, List<IzvorBodovanja> sources, List<TipDokumenta> types) {
        public Details {
            categories = List.copyOf(categories);
            criteria = List.copyOf(criteria);
            scales = List.copyOf(scales);
            requirements = List.copyOf(requirements);
            committee = List.copyOf(committee);
            sources = List.copyOf(sources);
            types = List.copyOf(types);
        }
    }

    private final CompetitionDao competitions = new CompetitionDao();
    private final CategoryDao categories = new CategoryDao();
    private final CriterionDao criteria = new CriterionDao();
    private final ScaleDao scales = new ScaleDao();
    private final DocumentDao documents = new DocumentDao();
    private final CommitteeDao committee = new CommitteeDao();
    private final ReferenceDao references = new ReferenceDao();
    private final ConnectionProvider connections;

    public CommitteeCompetitionService() { this(DatabaseConnection::getConnection); }

    CommitteeCompetitionService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public List<Konkurs> list(SessionUser actor) throws SQLException {
        requireCommittee(actor);
        return AccountTransaction.runAuthorized(actor, c -> {
            ApplicationReviewAccess.requireActive(c, actor);
            return competitions.findCommitteeCompetitions(c, actor.id());
        }, connections);
    }

    public Details details(SessionUser actor, long competitionId) throws SQLException {
        requireCommittee(actor);
        if (competitionId <= 0) throw new IllegalArgumentException("Neispravan ID konkursa.");
        return AccountTransaction.runAuthorized(actor, c -> {
            ApplicationReviewAccess.requireActive(c, actor);
            var competition = competitions.findCommitteeCompetition(c, actor.id(), competitionId)
                    .orElseThrow(Authorization::accessDenied);
            return new Details(competition, categories.findByCompetitionId(c, competitionId),
                    criteria.findByCompetitionId(c, competitionId), scales.findByCompetitionId(c, competitionId),
                    documents.findRequirementsByCompetitionId(c, competitionId),
                    committee.findByCompetitionId(c, competitionId), references.findScoringSources(c),
                    references.findDocumentTypes(c));
        }, connections);
    }

    private static void requireCommittee(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.KOMISIJA) throw Authorization.accessDenied();
    }
}
