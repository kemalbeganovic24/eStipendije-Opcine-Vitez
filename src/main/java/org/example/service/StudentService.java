package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.SessionUser;
import org.example.model.Role;
import org.example.model.Student;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import org.example.util.PasswordUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

public class StudentService {

    private final UserDao users;
    private final StudentDao students;
    private final AuditDao audit;
    private final ConnectionProvider connections;

    public StudentService() {
        this(new UserDao(), new StudentDao(), new AuditDao(), DatabaseConnection::getConnection);
    }

    StudentService(UserDao users, StudentDao students, AuditDao audit, ConnectionProvider connections) {
        this.users = Objects.requireNonNull(users);
        this.students = Objects.requireNonNull(students);
        this.audit = Objects.requireNonNull(audit);
        this.connections = Objects.requireNonNull(connections);
    }

    public void register(String firstName, String lastName, String username, String email, String password,
                         Student input) throws SQLException {
        String name = AccountValidation.personName(firstName, "Ime", 100, true);
        String surname = AccountValidation.personName(lastName, "Prezime", 100, true);
        String login = AccountValidation.username(username);
        String address = AccountValidation.email(email);
        AccountValidation.password(password);
        Student student = validateNewProfile(input);
        String hash = PasswordUtil.hash(password);
        try {
            AccountTransaction.execute(connection -> {
                long id = users.insert(connection, name, surname, login, address, hash, Role.STUDENT);
                students.insert(connection, id, student);
                audit.log(connection, id, "INSERT", "korisnici", id, "Registrovan studentski račun");
                return null;
            }, null, connections);
        } catch (SQLException exception) {
            throw AccountValidation.duplicateAsValidation(exception);
        }
    }

    public Student loadOwnProfile() throws SQLException {
        return findOwnProfile().orElseThrow();
    }

    public Optional<Student> findOwnProfile() throws SQLException {
        SessionUser actor = Authorization.require(Role.STUDENT);
        return AccountTransaction.runAuthorized(actor, connection -> ownProfile(connection, actor), connections);
    }

    public Student createOwnProfile(Student input) throws SQLException {
        SessionUser actor = Authorization.require(Role.STUDENT);
        Student profile = validateNewProfile(input);
        try {
            return AccountTransaction.runAuthorized(actor, connection -> {
                if (ownProfile(connection, actor).isPresent()) {
                    throw new IllegalArgumentException("Profil već postoji. Učitajte podatke ponovo.");
                }
                students.insert(connection, actor.id(), profile);
                Student saved = students.findByUserId(connection, actor.id()).orElseThrow();
                audit.log(connection, actor.id(), "INSERT", "studenti", saved.getId(), "Kreiran studentski profil");
                return saved;
            }, connections);
        } catch (SQLException exception) {
            throw AccountValidation.duplicateAsValidation(exception);
        }
    }

    public Student updateOwnProfile(Student input) throws SQLException {
        SessionUser actor = Authorization.require(Role.STUDENT);

        return AccountTransaction.runAuthorized(actor, connection -> {
            Student current = ownProfile(connection, actor).orElseThrow();
            Student changes = validateDetails(input, current);
            long userId = actor.id();
            students.update(connection, userId, changes);
            audit.log(
                    connection,
                    userId,
                    "UPDATE",
                    "studenti",
                    current.getId(),
                    "Ažuriran studentski profil"
            );
            return students.findByUserId(connection, userId)
                    .orElseThrow();
        }, connections);
    }

    private Optional<Student> ownProfile(Connection connection, SessionUser actor) throws SQLException {
        if (users.lockActiveAccount(connection, actor.id(), Role.STUDENT).isEmpty()) {
            throw Authorization.accessDenied();
        }
        return students.findByUserId(connection, actor.id());
    }

    private Student validateNewProfile(Student input) {
        String jmbg = StudentValidation.jmbg(input.getJmbg(), input.getDatumRodjenja());
        Student student = validateDetails(input, null);
        student.setJmbg(jmbg);
        student.setDatumRodjenja(input.getDatumRodjenja());
        return student;
    }

    private Student validateDetails(Student input, Student current) {
        Student result = new Student();
        result.setImeRoditelja(AccountValidation.personName(input.getImeRoditelja(), "Ime roditelja", 100, false));
        result.setAdresa(AccountValidation.textWithLetters(input.getAdresa(), "Adresa", 255, true));
        result.setMjesto(AccountValidation.textWithLetters(input.getMjesto(), "Mjesto", 120, true));
        result.setOpcina(AccountValidation.textWithLetters(input.getOpcina(), "Općina", 120, true));
        result.setTelefon(AccountValidation.phone(input.getTelefon(), false));
        result.setNazivFakulteta(AccountValidation.textWithLetters(input.getNazivFakulteta(), "Fakultet", 255, false));
        result.setNazivUniverziteta(AccountValidation.textWithLetters(input.getNazivUniverziteta(), "Univerzitet", 255, false));
        result.setSmjer(AccountValidation.textWithLetters(input.getSmjer(), "Smjer", 255, false));
        result.setCiklusStudija(input.getCiklusStudija());
        Integer year = input.getGodinaStudija();
        if (year != null && (year < 1 || year > 8)) {
            throw new IllegalArgumentException("Godina studija mora biti između 1 i 8.");
        }
        result.setGodinaStudija(year);
        result.setBrojIndeksa(AccountValidation.optional(input.getBrojIndeksa(), "Broj indeksa", 50));
        StudentValidation.average(input.getProsjekOcjena());
        result.setProsjekOcjena(input.getProsjekOcjena());
        result.setVrstaRacuna(input.getVrstaRacuna());
        String account = AccountValidation.optional(input.getBrojRacuna(), "Broj računa", 64);
        // Pri izmjeni drugih polja zadržava se postojeći broj računa, uključujući stare demo vrijednosti.
        if (current == null || !Objects.equals(account, current.getBrojRacuna())
                || result.getVrstaRacuna() != current.getVrstaRacuna()) {
            account = StudentValidation.bankAccount(account, result.getVrstaRacuna());
        }
        result.setBrojRacuna(account);
        result.setNazivBanke(AccountValidation.textWithLetters(input.getNazivBanke(), "Naziv banke", 150, false));
        return result;
    }
}
