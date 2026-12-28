package org.example.service;

import org.example.dao.AssignmentDao;
import org.example.dao.DocumentDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusDokumenta;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.sql.SQLException;
import java.util.Objects;

public final class DocumentReviewService {
    public static final int MAX_NOTE_LENGTH = 2000;

    private final AssignmentDao assignments = new AssignmentDao();
    private final DocumentDao documents = new DocumentDao();
    private final ConnectionProvider connections;

    public DocumentReviewService() {
        this(DatabaseConnection::getConnection);
    }

    DocumentReviewService(ConnectionProvider connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public void review(SessionUser actor, long applicationId, long documentId,
                       StatusDokumenta decision, String note) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.KOMISIJA) throw Authorization.accessDenied();
        if (applicationId <= 0 || documentId <= 0) {
            throw new IllegalArgumentException("Odaberite ispravnu prijavu i dokument.");
        }
        String normalizedNote = validateNote(decision, note);
        AccountTransaction.runAuthorized(actor, c -> {
            ApplicationReviewAccess.requireActive(c, actor);
            if (!assignments.lockDecisionAccess(c, applicationId, actor.id())) {
                throw new SecurityException("Samo aktivni, dodijeljeni član komisije može odlučivati tokom provjere prijave na zatvorenom konkursu.");
            }
            if (!documents.lockPendingLatestForReview(c, applicationId, documentId)) {
                throw new IllegalArgumentException("Dokument nije dostupan za odlučivanje. Osvježite prijavu; prethodne verzije i završene odluke nisu promjenljive.");
            }
            if (!documents.review(c, documentId, decision, normalizedNote, actor.id())) {
                throw new IllegalArgumentException("Dokument je u međuvremenu pregledan. Osvježite prijavu.");
            }
            // MySQL trigger evidentira vrijeme pregleda i DOCUMENT_REVIEW audit zapis.
            return null;
        }, connections);
    }

    public static String validateNote(StatusDokumenta decision, String note) {
        if (decision != StatusDokumenta.ODOBREN && decision != StatusDokumenta.ODBIJEN) {
            throw new IllegalArgumentException("Odaberite odobravanje ili odbijanje dokumenta.");
        }
        String normalized = note == null ? "" : note.strip();
        if (normalized.length() > MAX_NOTE_LENGTH) {
            throw new IllegalArgumentException("Napomena može imati najviše " + MAX_NOTE_LENGTH + " znakova.");
        }
        if (decision == StatusDokumenta.ODBIJEN && normalized.isBlank()) {
            throw new IllegalArgumentException("Unesite razlog odbijanja dokumenta.");
        }
        return normalized.isBlank() ? null : normalized;
    }
}
