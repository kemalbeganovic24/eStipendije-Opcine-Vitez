package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.DocumentDao;
import org.example.dao.SupplementRequestDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusDokumenta;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Objects;

public final class SupplementRequestService {
    public static final int MAX_REASON_LENGTH = 2000;
    private final SupplementRequestDao requests = new SupplementRequestDao();
    private final DocumentDao documents = new DocumentDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;

    public SupplementRequestService() {
        this(DatabaseConnection::getConnection);
    }

    SupplementRequestService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public static boolean canRequest(StatusPrijave application, StatusKonkursa competition,
                                     LocalDateTime deadline, LocalDateTime now) {
        return (application == StatusPrijave.PODNESENA || application == StatusPrijave.U_PROVJERI
                || application == StatusPrijave.DOPUNA_TRAZENA)
                && CommitteeWorkPolicy.canWrite(competition)
                && withinDeadline(deadline, now);
    }

    /** Odvojeno pravilo za studenta: već zatražena dopuna ostaje dostupna do roka.
     * Zabrana upisa komisiji na otvorenom konkursu ne ukida postojeće pravo studenta.
     */
    static boolean canReplace(StatusKonkursa competition, LocalDateTime deadline, LocalDateTime now) {
        return (competition == StatusKonkursa.OTVOREN || competition == StatusKonkursa.ZATVOREN)
                && withinDeadline(deadline, now);
    }

    private static boolean withinDeadline(LocalDateTime deadline, LocalDateTime now) {
        return deadline != null && now != null && !now.isAfter(deadline);
    }

    public static String normalizeReason(String reason) {
        String normalized = reason == null ? "" : reason.strip();
        if (normalized.isBlank()) throw new IllegalArgumentException("Unesite razlog zahtjeva za dopunu.");
        if (normalized.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Razlog može imati najviše " + MAX_REASON_LENGTH + " znakova.");
        }
        return normalized;
    }

    public void request(SessionUser actor, long applicationId, long documentId, String reason) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.KOMISIJA) throw Authorization.accessDenied();
        if (applicationId <= 0 || documentId <= 0) {
            throw new IllegalArgumentException("Odaberite važeći dokument prijave.");
        }
        String note = normalizeReason(reason);
        try {
            AccountTransaction.runAuthorized(actor, connection -> {
                ApplicationReviewAccess.requireActive(connection, actor);
                var context = requests.lockContext(connection, applicationId, actor.id())
                        .orElseThrow(Authorization::accessDenied);
                if (!canRequest(context.applicationStatus(), context.competitionStatus(),
                        context.deadline(), context.databaseNow())) {
                    throw new IllegalArgumentException("Dopuna je dostupna komisiji samo na zatvorenom konkursu, za prijavu u odgovarajućoj fazi i do roka dopune.");
                }
                if (!documents.lockPendingLatestForReview(connection, applicationId, documentId)) {
                    throw new IllegalArgumentException("Dokument nije dostupan za dopunu. Odaberite posljednju verziju na čekanju i osvježite prikaz.");
                }
                var document = documents.findById(connection, documentId).orElseThrow();
                if (document.getVerzija() >= 65535) {
                    throw new IllegalArgumentException("Dostignut je najveći broj verzija ovog dokumenta.");
                }
                if (!documents.review(connection, documentId, StatusDokumenta.DOPUNA_TRAZENA, note, actor.id())) {
                    throw new IllegalArgumentException("Dokument je u međuvremenu pregledan. Osvježite prijavu.");
                }
                // Trigger dokumenta postavlja status prijave i upisuje DOCUMENT_REVIEW.
                if (requests.currentStatus(connection, applicationId).orElse(null) != StatusPrijave.DOPUNA_TRAZENA) {
                    throw new SQLException("Status prijave nakon zahtjeva za dopunu nije ažuriran.");
                }
                if (context.applicationStatus() != StatusPrijave.DOPUNA_TRAZENA) {
                    audit.log(connection, actor.id(), "STATUS_CHANGE", "prijave", applicationId,
                            "Zatražena dopuna (" + context.applicationStatus() + " -> DOPUNA_TRAZENA), dokument " + documentId);
                }
                return null;
            }, connections);
        } catch (SQLException error) {
            if ("40001".equals(error.getSQLState()) || error.getErrorCode() == 1205) {
                throw new IllegalArgumentException("Prijava je u međuvremenu promijenjena. Osvježite prikaz i pokušajte ponovo.", error);
            }
            throw KonkursSqlErrors.translate(error);
        }
    }
}
