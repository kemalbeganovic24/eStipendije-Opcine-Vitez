
package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.dao.AssignmentDao;
import org.example.dao.CandidateDao;
import org.example.dao.CompetitionDao;
import org.example.dao.DocumentDao;
import org.example.dao.HouseholdDao;
import org.example.dao.UserDao;

import org.example.model.Application;
import org.example.model.DocumentPreviewEntry;
import org.example.model.AuthUser;
import org.example.model.HouseholdMember;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.Student;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

public class ApplicationDetailsService {

    private final ApplicationDao applicationDao = new ApplicationDao();
    private final AssignmentDao assignmentDao = new AssignmentDao();
    private final CandidateDao candidateDao = new CandidateDao();
    private final CompetitionDao competitionDao = new CompetitionDao();
    private final HouseholdDao householdDao = new HouseholdDao();
    private final DocumentDao documentDao = new DocumentDao();
    private final UserDao userDao = new UserDao();

    public record ApplicationDetails(
            Application application,
            Student student,
            AuthUser candidateAccount,
            Konkurs competition,
            List<HouseholdMember> household,
            List<DocumentPreviewEntry> documents,
            boolean canReviewDocuments
    ) {
        public ApplicationDetails {
            household = List.copyOf(household);
            documents = List.copyOf(documents);
        }
    }

    public ApplicationDetails getDetails(
            SessionUser actor,
            long applicationId
    ) throws SQLException {

        Objects.requireNonNull(actor, "Sesija je obavezna.");

        Authorization.requireCurrentSession(actor);

        if (actor.role() != Role.ADMIN) {
            throw new SecurityException(
                    "Samo administrator može pregledati detalje prijave."
            );
        }

        return loadDetails(actor, applicationId);
    }

    public ApplicationDetails getAssignedDetails(SessionUser actor, long applicationId) throws SQLException {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.KOMISIJA) throw Authorization.accessDenied();
        return loadDetails(actor, applicationId);
    }

    private ApplicationDetails loadDetails(SessionUser actor, long applicationId) throws SQLException {
        if (applicationId <= 0) {
            throw new IllegalArgumentException(
                    "ID prijave mora biti pozitivan."
            );
        }

        return AccountTransaction.runAuthorized(
                actor,
                connection -> {

                    ApplicationReviewAccess.requireApplication(connection, actor, applicationId);

                    Application application = applicationDao
                            .findById(connection, applicationId)
                            .orElseThrow(() ->
                                    new IllegalArgumentException(
                                            "Prijava nije pronađena."
                                    )
                            );

                    Student student = candidateDao
                            .findById(
                                    connection,
                                    application.getStudentId()
                            )
                            .orElseThrow(() ->
                                    new IllegalStateException(
                                            "Kandidat nije pronađen."
                                    )
                            );

                    AuthUser candidateAccount = userDao
                            .findById(
                                    connection,
                                    student.getKorisnikId()
                            )
                            .orElseThrow(() ->
                                    new IllegalStateException(
                                            "Korisnički račun kandidata nije pronađen."
                                    )
                            );

                    Konkurs competition = competitionDao
                            .findById(
                                    connection,
                                    application.getKonkursId()
                            )
                            .orElseThrow(() ->
                                    new IllegalStateException(
                                            "Konkurs nije pronađen."
                                    )
                            );

                    List<HouseholdMember> household =
                            householdDao.findByApplication(
                                    connection,
                                    applicationId
                            );

                    List<DocumentPreviewEntry> documents =
                            documentDao.findPreviewEntries(
                                    connection,
                                    applicationId
                            );

                    boolean canReviewDocuments = actor.role() == Role.KOMISIJA
                            && assignmentDao.lockDecisionAccess(connection, applicationId, actor.id());

                    return new ApplicationDetails(
                            application,
                            student,
                            candidateAccount,
                            competition,
                            household,
                            documents,
                            canReviewDocuments
                    );
                }
        );
    }
}
