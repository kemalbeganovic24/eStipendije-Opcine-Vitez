package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.util.PasswordUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public class KorisnikService {

    private final UserDao users = new UserDao();
    private final AuditDao audit = new AuditDao();

    public List<AuthUser> listUsers() throws SQLException {
        AuthUser actor = Authorization.require(Role.ADMIN);
        return AccountTransaction.run(connection -> {
            requireActive(connection, actor);
            return users.findAll(connection);
        });
    }

    public void createStaff(String firstName, String lastName, String username, String email, String password,
                            Role role) throws SQLException {
        AuthUser actor = Authorization.require(Role.ADMIN);
        if (role != Role.ADMIN && role != Role.KOMISIJA) {
            throw new IllegalArgumentException("Odaberite ulogu administratora ili člana komisije.");
        }
        String name = AccountValidation.required(firstName, "Ime", 100);
        String surname = AccountValidation.required(lastName, "Prezime", 100);
        String login = AccountValidation.username(username);
        String address = AccountValidation.email(email);
        AccountValidation.password(password);
        String hash = PasswordUtil.hash(password);
        try {
            AccountTransaction.run(connection -> {
                lockAdministration(connection, actor);
                long id = users.insert(connection, name, surname, login, address, hash, role);
                audit.log(connection, actor.user().getId(), "INSERT", "korisnici", id, "Kreiran službeni račun");
                return null;
            });
        } catch (SQLException exception) {
            throw AccountValidation.duplicateAsValidation(exception);
        }
    }

    public void deactivate(long userId) throws SQLException {
        AuthUser actor = Authorization.require(Role.ADMIN);
        long actorId = actor.user().getId();
        if (userId == actorId) {
            throw new IllegalArgumentException("Ne možete deaktivirati vlastiti račun.");
        }
        AccountTransaction.run(connection -> {
            lockAdministration(connection, actor);
            if (!users.deactivate(connection, userId)) {
                throw new IllegalArgumentException("Korisnički račun nije aktivan ili ne postoji.");
            }
            audit.log(connection, actorId, "STATUS_CHANGE", "korisnici", userId, "Deaktiviran korisnički račun");
            return null;
        });
    }

    public void resetPassword(long userId, String password) throws SQLException {
        AuthUser actor = Authorization.require(Role.ADMIN);
        AccountValidation.password(password);
        String hash = PasswordUtil.hash(password);
        AccountTransaction.run(connection -> {
            lockAdministration(connection, actor);
            if (!users.updatePassword(connection, userId, hash)) {
                throw new IllegalArgumentException("Korisnički račun nije aktivan ili ne postoji.");
            }
            audit.log(connection, actor.user().getId(), "UPDATE", "korisnici", userId, "Administratorski reset lozinke");
            return null;
        });
    }

    public void changeOwnPassword(String currentPassword, String newPassword) throws SQLException {
        AuthUser actor = Authorization.require(Role.values());
        AccountValidation.password(newPassword);
        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new IllegalArgumentException("Unesite trenutnu lozinku.");
        }
        AccountTransaction.run(connection -> {
            if (!PasswordUtil.verify(currentPassword, requireActive(connection, actor))) {
                throw new IllegalArgumentException("Trenutna lozinka nije ispravna.");
            }
            long id = actor.user().getId();
            users.updatePassword(connection, id, PasswordUtil.hash(newPassword));
            audit.log(connection, id, "UPDATE", "korisnici", id, "Korisnik je promijenio lozinku");
            return null;
        });
    }

    private String requireActive(Connection connection, AuthUser actor) throws SQLException {
        return users.lockActiveAccount(connection, actor.user().getId(), actor.role())
                .orElseThrow(Authorization::accessDenied);
    }

    private void lockAdministration(Connection connection, AuthUser actor) throws SQLException {
        // Zaključavanje reda uloga prije računa omogućava dosljedan redoslijed zaključavanja.
        users.lockAdminRole(connection);
        requireActive(connection, actor);
    }
}
