package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.SessionUser;
import org.example.model.Role;
import org.example.model.Student;
import org.example.util.PasswordUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

public class StudentService {

    private final UserDao users = new UserDao();
    private final StudentDao students = new StudentDao();
    private final AuditDao audit = new AuditDao();

    public void register(String firstName, String lastName, String username, String email, String password,
                         Student input) throws SQLException {
        String name = AccountValidation.required(firstName, "Ime", 100);
        String surname = AccountValidation.required(lastName, "Prezime", 100);
        String login = AccountValidation.username(username);
        String address = AccountValidation.email(email);
        AccountValidation.password(password);
        String jmbg = StudentValidation.jmbg(input.getJmbg(), input.getDatumRodjenja());
        Student student = validateDetails(input, null);
        student.setJmbg(jmbg);
        student.setDatumRodjenja(input.getDatumRodjenja());
        String hash = PasswordUtil.hash(password);
        try {
            AccountTransaction.run(connection -> {
                long id = users.insert(connection, name, surname, login, address, hash, Role.STUDENT);
                students.insert(connection, id, student);
                audit.log(connection, id, "INSERT", "korisnici", id, "Registrovan studentski račun");
                return null;
            });
        } catch (SQLException exception) {
            throw AccountValidation.duplicateAsValidation(exception);
        }
    }

    public Student loadOwnProfile() throws SQLException {
        SessionUser actor = Authorization.require(Role.STUDENT);

        return AccountTransaction.runAuthorized(actor, connection -> {
            return ownProfile(connection, actor);
        });
    }



    public Student updateOwnProfile(Student input) throws SQLException {
        SessionUser actor = Authorization.require(Role.STUDENT);

        return AccountTransaction.runAuthorized(actor, connection -> {
            Student current = ownProfile(connection, actor);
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
        });
    }



    private Student ownProfile(Connection connection, SessionUser actor)
            throws SQLException {

        long userId = actor.id();

        if (users.lockActiveAccount(
                connection, userId, Role.STUDENT).isEmpty()) {
            throw Authorization.accessDenied();
        }

        return students.findByUserId(connection, userId)
                .orElseThrow();
    }

    private Student validateDetails(Student input, Student current) {
        Student result = new Student();
        result.setImeRoditelja(AccountValidation.optional(input.getImeRoditelja(), "Ime roditelja", 100));
        result.setAdresa(AccountValidation.required(input.getAdresa(), "Adresa", 255));
        result.setMjesto(AccountValidation.required(input.getMjesto(), "Mjesto", 120));
        result.setOpcina(AccountValidation.required(input.getOpcina(), "Općina", 120));
        result.setTelefon(AccountValidation.optional(input.getTelefon(), "Telefon", 30));
        result.setNazivFakulteta(AccountValidation.optional(input.getNazivFakulteta(), "Fakultet", 255));
        result.setNazivUniverziteta(AccountValidation.optional(input.getNazivUniverziteta(), "Univerzitet", 255));
        result.setSmjer(AccountValidation.optional(input.getSmjer(), "Smjer", 255));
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
        result.setNazivBanke(AccountValidation.optional(input.getNazivBanke(), "Naziv banke", 150));
        return result;
    }
}
