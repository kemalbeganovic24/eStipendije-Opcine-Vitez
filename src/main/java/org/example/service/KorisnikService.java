package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.util.PasswordUtil;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import java.util.Objects;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public class KorisnikService {

    private final UserDao users;
    private final AuditDao audit;
    private final ConnectionProvider connectionProvider;

    public KorisnikService() {
        this(
                new UserDao(),
                new AuditDao(),
                DatabaseConnection::getConnection
        );
    }

    KorisnikService(
            UserDao users,
            AuditDao audit,
            ConnectionProvider connectionProvider
    ) {
        this.users = Objects.requireNonNull(users);
        this.audit = Objects.requireNonNull(audit);
        this.connectionProvider =
                Objects.requireNonNull(connectionProvider);
    }

    public List<AuthUser> listUsers() throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        return AccountTransaction.runAuthorized(actor, connection -> {
            requireActive(connection, actor);
            return users.findAll(connection);
        }, connectionProvider);
    }

    public void createStaff(String firstName, String lastName, String username, String email, String password,
                            Role role) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        if (role != Role.ADMIN && role != Role.KOMISIJA) {
            throw new IllegalArgumentException("Odaberite ulogu administratora ili člana komisije.");
        }
        String name = AccountValidation.personName(firstName, "Ime", 100, true);
        String surname = AccountValidation.personName(lastName, "Prezime", 100, true);
        String login = AccountValidation.username(username);
        String address = AccountValidation.email(email);
        AccountValidation.password(password);
        String hash = PasswordUtil.hash(password);
        try {
            AccountTransaction.runAuthorized(actor, connection -> {
                lockAdministration(connection, actor);
                long id = users.insert(connection, name, surname, login, address, hash, role);
                audit.log(connection, actor.id(), "INSERT", "korisnici", id, "Kreiran službeni račun");
                return null;
            }, connectionProvider);
        } catch (SQLException exception) {
            throw AccountValidation.duplicateAsValidation(exception);
        }
    }

    public void deactivate(long userId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        long actorId = actor.id();
        if (userId == actorId) {
            throw new IllegalArgumentException("Ne možete deaktivirati vlastiti račun.");
        }
        AccountTransaction.runAuthorized(actor, connection -> {
            lockAdministration(connection, actor);
            if (!users.deactivate(connection, userId)) {
                throw new IllegalArgumentException("Korisnički račun nije aktivan ili ne postoji.");
            }
            audit.log(connection, actorId, "STATUS_CHANGE", "korisnici", userId, "Deaktiviran korisnički račun");
            return null;
        }, connectionProvider);
    }

    public void resetPassword(long userId, String password) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        AccountValidation.password(password);
        String hash = PasswordUtil.hash(password);
        AccountTransaction.runAuthorized(actor, connection -> {
            lockAdministration(connection, actor);
            if (!users.updatePassword(connection, userId, hash)) {
                throw new IllegalArgumentException("Korisnički račun nije aktivan ili ne postoji.");
            }
            audit.log(connection, actor.id(), "UPDATE", "korisnici", userId, "Administratorski reset lozinke");
            return null;
        }, connectionProvider);
    }


    public void changeOwnPassword(
            String currentPassword,
            String newPassword
    ) throws SQLException {
        SessionUser actor = Authorization.require(Role.values());

        AccountValidation.password(newPassword);

        if (currentPassword == null || currentPassword.isEmpty()) {
            throw new IllegalArgumentException(
                    "Unesite trenutnu lozinku."
            );
        }

        AccountTransaction.runAuthorized(actor, connection -> {
            String currentHash = requireActive(connection, actor);

            if (!PasswordUtil.verify(currentPassword, currentHash)) {
                throw new IllegalArgumentException(
                        "Trenutna lozinka nije ispravna."
                );
            }

            if (PasswordUtil.verify(newPassword, currentHash)) {
                throw new IllegalArgumentException(
                        "Nova lozinka mora biti različita od trenutne."
                );
            }

            String newHash = PasswordUtil.hash(newPassword);
            long id = actor.id();

            if (!users.updatePassword(connection, id, newHash)) {
                throw new SecurityException(
                        "Promjena lozinke nije uspjela."
                );
            }

            audit.log(
                    connection,
                    id,
                    "UPDATE",
                    "korisnici",
                    id,
                    "Korisnik je promijenio lozinku"
            );

            return null;
        },connectionProvider);
    }


    private String requireActive(Connection connection, SessionUser actor)
            throws SQLException {
        return users.lockActiveAccount(
                connection, actor.id(), actor.role()
        ).orElseThrow(Authorization::accessDenied);
    }

    private void lockAdministration(Connection connection, SessionUser actor)
            throws SQLException {
        users.lockAdminRole(connection);
        requireActive(connection, actor);
    }
}
