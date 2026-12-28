package org.example.service;

import org.example.dao.AppealDao;
import org.example.dao.AuditDao;
import org.example.model.Appeal;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusZalbe;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/**
 * Žalbe na objavljenu preliminarnu rang-listu: student podnosi u roku, imenovani član komisije odlučuje.
 * Rok, tip i status liste te ovlaštenje odlučivanja dodatno čuvaju okidači baze.
 */
public final class AppealService {
    public static final int MAX_TEXT_LENGTH = 3000;
    private final AppealDao appeals = new AppealDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;

    public AppealService() {
        this(DatabaseConnection::getConnection);
    }

    AppealService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public static boolean canAppeal(AppealDao.StudentRow row) {
        return row.appealId() == null && row.deadline() != null && row.now() != null
                && !row.now().isAfter(row.deadline());
    }

    public static String normalizeText(String text, String emptyMessage) {
        String normalized = text == null ? "" : text.strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(emptyMessage);
        if (normalized.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("Tekst može imati najviše " + MAX_TEXT_LENGTH + " znakova.");
        }
        return normalized;
    }

    public List<AppealDao.StudentRow> myAppeals(SessionUser actor) throws SQLException {
        requireRole(actor, Role.STUDENT);
        return AccountTransaction.runAuthorized(actor,
                c -> appeals.findStudentRows(c, actor.id()), connections);
    }

    public long submit(SessionUser actor, long applicationId, long rankListId, String text) throws SQLException {
        requireRole(actor, Role.STUDENT);
        String content = normalizeText(text, "Unesite tekst žalbe.");
        try {
            return AccountTransaction.runAuthorized(actor, c -> {
                if (!appeals.studentOwnsApplication(c, applicationId, actor.id())) {
                    throw Authorization.accessDenied();
                }
                long id = appeals.insert(c, new Appeal(applicationId, rankListId, content));
                audit.log(c, actor.id(), "INSERT", "zalbe", id,
                        "Podnesena žalba na preliminarnu rang-listu " + rankListId + ".");
                return id;
            }, connections);
        } catch (SQLException error) {
            if (error.getErrorCode() == 1062) {
                throw new IllegalArgumentException("Žalbu na ovu listu ste već podnijeli.", error);
            }
            throw KonkursSqlErrors.translate(error);
        }
    }

    /** Administrator vidi sve žalbe, član komisije samo žalbe konkursa na kojima je imenovan. */
    public List<AppealDao.ReviewRow> review(SessionUser actor) throws SQLException {
        requireRole(actor, Role.ADMIN, Role.KOMISIJA);
        Long reviewer = actor.role() == Role.KOMISIJA ? actor.id() : null;
        return AccountTransaction.runAuthorized(actor,
                c -> appeals.findReviewRows(c, reviewer), connections);
    }

    public void startReview(SessionUser actor, long appealId) throws SQLException {
        requireRole(actor, Role.KOMISIJA);
        try {
            AccountTransaction.runAuthorized(actor, c -> {
                requireMember(c, actor, appealId);
                if (!appeals.startReview(c, appealId)) {
                    throw new IllegalArgumentException("Žalba nije u statusu Podnesena. Osvježite prikaz.");
                }
                return null;
            }, connections);
        } catch (SQLException error) {
            throw KonkursSqlErrors.translate(error);
        }
    }

    public void resolve(SessionUser actor, long appealId, StatusZalbe decision, String reason) throws SQLException {
        requireRole(actor, Role.KOMISIJA);
        if (decision != StatusZalbe.USVOJENA && decision != StatusZalbe.ODBIJENA) {
            throw new IllegalArgumentException("Odluka mora biti usvajanje ili odbijanje žalbe.");
        }
        String explanation = normalizeText(reason, "Obrazloženje odluke je obavezno.");
        try {
            AccountTransaction.runAuthorized(actor, c -> {
                requireMember(c, actor, appealId);
                if (!appeals.resolve(c, appealId, decision, explanation, actor.id())) {
                    throw new IllegalArgumentException("Žalba je već riješena. Osvježite prikaz.");
                }
                return null;
            }, connections);
        } catch (SQLException error) {
            throw KonkursSqlErrors.translate(error);
        }
    }

    private void requireMember(java.sql.Connection c, SessionUser actor, long appealId) throws SQLException {
        if (!appeals.isAppointedMember(c, appealId, actor.id())) {
            throw new IllegalArgumentException("Odluku o žalbi može donijeti samo član komisije imenovan na ovom konkursu.");
        }
    }

    private static void requireRole(SessionUser actor, Role... allowed) {
        Authorization.requireCurrentSession(actor);
        if (!java.util.Arrays.asList(allowed).contains(actor.role())) throw Authorization.accessDenied();
    }

}
