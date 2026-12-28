package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.dao.AuditDao;
import org.example.dao.CriterionDao;
import org.example.dao.FactDao;
import org.example.dao.HouseholdDao;
import org.example.dao.ScaleDao;
import org.example.dao.ScoreDao;
import org.example.model.Application;
import org.example.model.HouseholdMember;
import org.example.model.Role;
import org.example.model.ScoreItem;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;
import org.example.service.ScoreCalculator.Input;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public class ScoringService {
    public record Line(String criterion, BigDecimal max, BigDecimal automatic, BigDecimal finalPoints,
                       boolean manual) {}

    private final ApplicationDao applications = new ApplicationDao();
    private final CriterionDao criteria = new CriterionDao();
    private final ScaleDao scales = new ScaleDao();
    private final ScoreDao scores = new ScoreDao();
    private final HouseholdDao households = new HouseholdDao();
    private final FactDao facts = new FactDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;

    public ScoringService() {
        this(DatabaseConnection::getConnection);
    }

    ScoringService(ConnectionProvider connections) {
        this.connections = connections;
    }

    public List<ScoreItem> calculate(SessionUser actor, long applicationId) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA) {
            throw Authorization.accessDenied();
        }
        return AccountTransaction.runAuthorized(actor, c -> {
            Application app = applications.findById(c, applicationId)
                    .orElseThrow(() -> new IllegalArgumentException("Prijava ne postoji."));
            if (app.getStatus() == StatusPrijave.DRAFT || app.getStatus() == StatusPrijave.POVUCENA) {
                throw new IllegalArgumentException("Bodovanje je moguće samo za podnesenu prijavu.");
            }
            if (app.getKategorijaId() == null || app.getKategorijaId() == 0) {
                throw new IllegalArgumentException("Prijava nema kategoriju.");
            }
            var members = households.findByApplication(c, app.getId());
            var entered = facts.findByApplication(c, app.getId());
            for (var criterion : criteria.findActiveForCategory(c, app.getKonkursId(), app.getKategorijaId())) {
                Input input = input(criterion.getIzvorSifra(), app, members, entered);
                var bands = scales.findByCriterionId(c, criterion.getId());
                BigDecimal points = ScoreCalculator.points(criterion, bands, input);
                var existing = scores.findByApplicationAndCriterion(c, app.getId(), criterion.getId());
                if (existing.isPresent()) {
                    scores.updateAutomatic(c, existing.get().getId(), input.number(), points);
                } else {
                    scores.insert(c, new ScoreItem(app.getId(), criterion.getId(), input.number(), points));
                }
            }
            audit.log(c, actor.id(), "UPDATE", "bodovi_prijave", app.getId(), "Izračunati bodovi prijave");
            return scores.findByApplicationId(c, app.getId());
        }, connections);
    }

    public List<Line> lines(SessionUser actor, long applicationId) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA) {
            throw Authorization.accessDenied();
        }
        return AccountTransaction.runAuthorized(actor, c -> {
            var result = new java.util.ArrayList<Line>();
            for (ScoreItem item : scores.findByApplicationId(c, applicationId)) {
                var criterion = criteria.findById(c, item.getKriterijId()).orElse(null);
                result.add(new Line(criterion == null ? "Kriterij " + item.getKriterijId() : criterion.getNaziv(),
                        criterion == null ? null : criterion.getMaxBodova(), item.getAutomatskiBodovi(),
                        item.getKonacniBodovi(), item.isJeRucnoKorigovano()));
            }
            return result;
        }, connections);
    }

    public static BigDecimal totalOf(List<Line> lines) {
        return lines.stream().map(Line::finalPoints).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static BigDecimal total(List<ScoreItem> items) {
        return items.stream().map(ScoreItem::getKonacniBodovi).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Input input(String source, Application app, List<HouseholdMember> members,
                               Map<String, FactDao.Fact> entered) {
        return switch (source) {
            case "PROSJEK_OCJENA" -> Input.of(app.getProsjekOcjenaSnapshot());
            case "GODINA_STUDIJA" -> app.getGodinaStudijaSnapshot() == null ? Input.NONE
                    : Input.of(BigDecimal.valueOf(app.getGodinaStudijaSnapshot()));
            case "BROJ_CLANOVA" -> Input.of(BigDecimal.valueOf(members.size()));
            case "PRIHOD_PO_CLANU" -> members.isEmpty() ? Input.NONE : Input.of(incomePerMember(members));
            default -> {
                var fact = entered.get(source);
                yield fact == null || !fact.verified() ? Input.NONE : new Input(fact.number(), fact.flag());
            }
        };
    }

    static BigDecimal incomePerMember(List<HouseholdMember> members) {
        BigDecimal total = members.stream().flatMap(m -> m.incomes().stream())
                .map(HouseholdMember.Income::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return total.divide(BigDecimal.valueOf(members.size()), 2, RoundingMode.HALF_UP);
    }
}
