package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.dao.AuditDao;
import org.example.dao.CategoryDao;
import org.example.dao.CompetitionDao;
import org.example.dao.HouseholdDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.Application;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusKonkursa;
import org.example.model.Student;
import org.example.service.ApplicationImportFile.Entry;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import org.example.util.DateTimes;
import org.example.util.PasswordUtil;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static org.example.service.ApplicationImportFile.invalid;

/** VES-47: pregled bez upisa, zatim atomski uvoz odobrenih nacrta. */
public class ApplicationImportService {
    private final ConnectionProvider connections;
    private final UserDao users = new UserDao();
    private final StudentDao students = new StudentDao();
    private final CompetitionDao competitions = new CompetitionDao();
    private final CategoryDao categories = new CategoryDao();
    private final ApplicationDao applications = new ApplicationDao();
    private final HouseholdDao households = new HouseholdDao();
    private final AuditDao audit = new AuditDao();

    public ApplicationImportService() {
        this(DatabaseConnection::getConnection);
    }

    ApplicationImportService(ConnectionProvider connections) {
        this.connections = connections;
    }

    public record Target(long competitionId, long categoryId, String competition, String category) {
        @Override public String toString() {
            return competition + " / " + category;
        }
    }

    public record Row(int number, String name, String username, String faculty, BigDecimal average, boolean newAccount) {}

    private record Candidate(Entry entry, Long studentId) {}

    // Sačuvaj tačno pregledane podatke. Datoteka se nakon potvrde više ne čita.
    public static final class Preview {
        private final SessionUser actor;
        private final Target target;
        private final List<Candidate> candidates;

        private Preview(SessionUser actor, Target target, List<Candidate> candidates) {
            this.actor = actor;
            this.target = target;
            this.candidates = List.copyOf(candidates);
        }

        public List<Row> rows() {
            return candidates.stream().map(candidate -> {
                Entry e = candidate.entry();
                return new Row(e.row(), e.firstName() + " " + e.lastName(), e.username(), e.studies().faculty(),
                        e.studies().average(), candidate.studentId() == null);
            }).toList();
        }
    }

    public record Result(int imported, int newAccounts) {}

    public List<Target> targets(SessionUser actor) throws SQLException {
        requireAdmin(actor);
        return AccountTransaction.runAuthorized(actor, c -> {
            checkActive(c, actor);
            var options = new ArrayList<Target>();
            for (var competition : competitions.findByStatus(c, StatusKonkursa.OTVOREN)) {
                if (!DraftRules.open(competition, DateTimes.nowUtc())) continue;
                for (var category : categories.findByCompetitionId(c, competition.getId())) {
                    if (category.isAktivna()) options.add(target(competition, category));
                }
            }
            return List.copyOf(options);
        }, connections);
    }

    public Preview preview(SessionUser actor, Target target, Path path) throws SQLException {
        requireAdmin(actor);
        var entries = ApplicationImportFile.read(path);
        return AccountTransaction.runAuthorized(actor, c -> {
            checkActive(c, actor);
            checkTarget(c, target);
            var candidates = new ArrayList<Candidate>();
            for (Entry entry : entries) {
                candidates.add(new Candidate(entry, checkCandidate(c, target, entry)));
            }
            return new Preview(actor, target, candidates);
        }, connections);
    }

    public Result save(SessionUser actor, Preview preview) throws SQLException {
        requireAdmin(actor);
        if (preview.actor != actor) throw Authorization.accessDenied();

        // Lozinke se ne uvoze. Za pristup novom računu administrator pojedinačno postavlja lozinku.
        // Skupo hashiranje završiti prije zaključavanja redova u bazi.
        var passwords = new HashMap<Integer, String>();
        for (var candidate : preview.candidates) {
            if (candidate.studentId() == null) {
                Authorization.requireCurrentSession(actor);
                passwords.put(candidate.entry().row(), PasswordUtil.hash(UUID.randomUUID().toString()));
            }
        }

        return AccountTransaction.runAuthorized(actor, c -> {
            checkActive(c, actor);
            checkTarget(c, preview.target);
            for (var candidate : preview.candidates) {
                Entry entry = candidate.entry();
                Long current = checkCandidate(c, preview.target, entry);
                if (!Objects.equals(current, candidate.studentId())) {
                    throw invalid(entry.row(), "Profil se promijenio. Ponovo pregledajte datoteku.");
                }
                try {
                    long studentId = current != null ? current : createStudent(c, actor, entry, passwords.get(entry.row()));
                    createDraft(c, actor, preview.target, entry, studentId);
                } catch (SQLException error) {
                    throw translate(entry.row(), error);
                }
            }
            return new Result(preview.candidates.size(), passwords.size());
        }, connections);
    }

    private void requireAdmin(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN) throw Authorization.accessDenied();
    }

    private void checkActive(Connection c, SessionUser actor) throws SQLException {
        if (users.lockActiveAccount(c, actor.id(), Role.ADMIN).isEmpty()) throw Authorization.accessDenied();
    }

    private Target target(Konkurs competition, Kategorija category) {
        return new Target(competition.getId(), category.getId(), competition.getNaziv(), category.getNaziv());
    }

    private void checkTarget(Connection c, Target selected) throws SQLException {
        var competition = competitions.findForApplication(c, selected.competitionId())
                .filter(k -> DraftRules.open(k, DateTimes.nowUtc()))
                .orElseThrow(() -> new IllegalArgumentException("Konkurs nije otvoren za prijave."));
        categories.findByCompetitionId(c, selected.competitionId()).stream()
                .filter(k -> k.isAktivna() && target(competition, k).equals(selected)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Odabrana kategorija nije dostupna na ovom konkursu."));
    }

    private Long checkCandidate(Connection c, Target target, Entry e) throws SQLException {
        var existing = students.findByJmbg(c, e.jmbg());
        if (existing.isEmpty()) {
            if (users.usernameOrEmailExists(c, e.username(), e.email())) {
                throw invalid(e.row(), "Korisničko ime ili e-mail već pripada drugom računu.");
            }
            return null;
        }
        var student = existing.get();
        if (applications.findByStudentAndCompetition(c, student.getId(), target.competitionId()).isPresent()) {
            throw invalid(e.row(), "Za ovaj JMBG već postoji prijava ili nacrt na odabranom konkursu.");
        }
        var account = users.findById(c, student.getKorisnikId()).orElseThrow(Authorization::accessDenied);
        var user = account.user();
        if (account.role() != Role.STUDENT || !user.isAktivan() || !e.birth().equals(student.getDatumRodjenja())
                || !user.getIme().equalsIgnoreCase(e.firstName()) || !user.getPrezime().equalsIgnoreCase(e.lastName())
                || !user.getKorisnickoIme().equalsIgnoreCase(e.username()) || !user.getEmail().equalsIgnoreCase(e.email())) {
            throw invalid(e.row(), "Podaci se ne podudaraju s aktivnim studentskim računom za ovaj JMBG.");
        }
        return student.getId();
    }

    private long createStudent(Connection c, SessionUser actor, Entry e, String hash) throws SQLException {
        long userId = users.insert(c, e.firstName(), e.lastName(), e.username(), e.email(), hash, Role.STUDENT);
        var contact = e.contact();
        var studies = e.studies();
        var student = new Student(userId, e.birth(), contact.address(), contact.town(), contact.municipality());
        student.setJmbg(e.jmbg());
        student.setTelefon(contact.phone());
        student.setImeRoditelja(contact.parent());
        student.setNazivUniverziteta(studies.university());
        student.setNazivFakulteta(studies.faculty());
        student.setSmjer(studies.program());
        student.setCiklusStudija(studies.cycle());
        student.setGodinaStudija(studies.year());
        student.setProsjekOcjena(studies.average());
        students.insert(c, userId, student);
        audit.log(c, actor.id(), "INSERT", "korisnici", userId, "Uvoz studentskog računa i profila");
        return students.findByUserId(c, userId).orElseThrow().getId();
    }

    private void createDraft(Connection c, SessionUser actor, Target target, Entry e, long studentId) throws SQLException {
        var draft = new Application(studentId, target.competitionId(), target.categoryId());
        e.studies().applyTo(draft);
        long applicationId = applications.insert(c, draft);
        households.insert(c, applicationId, e.applicant());
        audit.log(c, actor.id(), "INSERT", "prijave", applicationId, "Uvezen nacrt prijave iz CSV/Excel datoteke");
    }

    private SQLException translate(int row, SQLException error) {
        try {
            return AccountValidation.duplicateAsValidation(KonkursSqlErrors.applicationInsert(error));
        } catch (IllegalArgumentException duplicate) {
            throw invalid(row, duplicate.getMessage());
        }
    }
}
