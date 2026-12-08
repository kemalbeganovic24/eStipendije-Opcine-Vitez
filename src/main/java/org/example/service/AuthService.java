package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.util.PasswordUtil;
import org.example.model.SessionUser;

import java.sql.SQLException;
import java.util.Optional;

public class AuthService {

    static final int MAX_ATTEMPTS = 5;
    static final int LOCK_MINUTES = 15;


    private final UserDao userDao;
    private final AuditDao auditDao;

    public AuthService() {
        this(new UserDao(), new AuditDao());
    }

    AuthService(UserDao userDao, AuditDao auditDao) {
        this.userDao = java.util.Objects.requireNonNull(userDao);
        this.auditDao = java.util.Objects.requireNonNull(auditDao);
    }


    public Optional<AuthUser> login(String username, String password) throws SQLException {
        Optional<AuthUser> found = userDao.findByUsername(username.trim());
        if (found.isEmpty()) {
            auditDao.log(null, "LOGIN_FAILED", "korisnici", null, "Nepoznato korisnicko ime");
            return Optional.empty();
        }
        AuthUser auth = found.get();
        long id = auth.user().getId();
        if (!auth.user().isAktivan()) {
            auditDao.log(id, "LOGIN_FAILED", "korisnici", id, "Deaktiviran racun");
            return Optional.empty();
        }
        if (userDao.isLocked(id)) {
            auditDao.log(id, "LOGIN_FAILED", "korisnici", id, "Racun je zakljucan");
            throw new AccountLockedException(
                    "Račun je privremeno zaključan zbog previše pokušaja. Pokušajte kasnije.");
        }
        String hash = auth.user().getLozinkaHash();
        if (PasswordUtil.verify(password, hash)) {
            if (!userDao.registerSuccessfulLogin(id, hash)) {
                return Optional.empty();
            }
            auditDao.log(id, "LOGIN", "korisnici", id, "Uspjesna prijava");
            return found;
        }
        userDao.registerFailedLogin(id, hash, MAX_ATTEMPTS, LOCK_MINUTES);
        auditDao.log(id, "LOGIN_FAILED", "korisnici", id, "Pogresna lozinka");
        return Optional.empty();
    }


    public void logout(AuthUser auth) throws SQLException {
        java.util.Objects.requireNonNull(auth, "Korisnik je obavezan.");
        logoutById(auth.user().getId());
    }

    public void logout(SessionUser user) throws SQLException {
        java.util.Objects.requireNonNull(user, "Sesijski korisnik je obavezan.");
        logoutById(user.id());
    }

    private void logoutById(long userId) throws SQLException {
        auditDao.log(userId, "LOGOUT", "korisnici", userId, "Odjava");
    }

}
