package ba.vitez.estipendija.service;

import ba.vitez.estipendija.dao.AuditDao;
import ba.vitez.estipendija.dao.UserDao;
import ba.vitez.estipendija.model.User;
import ba.vitez.estipendija.util.PasswordUtil;

import java.sql.SQLException;
import java.util.Optional;

public class AuthService {

    static final int MAX_ATTEMPTS = 5;
    static final int LOCK_MINUTES = 15;

    private final UserDao userDao = new UserDao();
    private final AuditDao auditDao = new AuditDao();

    /**
     * Prijava. Vraca korisnika ako su podaci tacni, prazan Optional ako nisu.
     * Baca AccountLockedException ako je racun zakljucan.
     * Poruka je ista za nepostojeci racun i pogresnu lozinku (ne odaje koji korisnici postoje).
     */
    public Optional<User> login(String username, String password) throws SQLException {
        Optional<User> found = userDao.findByUsername(username.trim());
        if (found.isEmpty()) {
            auditDao.log(null, "LOGIN_FAILED", "korisnici", null, "Nepoznato korisnicko ime");
            return Optional.empty();
        }
        User user = found.get();
        if (!user.enabled()) {
            auditDao.log(user.id(), "LOGIN_FAILED", "korisnici", user.id(), "Deaktiviran racun");
            return Optional.empty();
        }
        if (userDao.isLocked(user.id())) {
            auditDao.log(user.id(), "LOGIN_FAILED", "korisnici", user.id(), "Racun je zakljucan");
            throw new AccountLockedException(
                    "Račun je privremeno zaključan zbog previše pokušaja. Pokušajte kasnije.");
        }
        if (PasswordUtil.verify(password, user.passwordHash())) {
            userDao.registerSuccessfulLogin(user.id());
            auditDao.log(user.id(), "LOGIN", "korisnici", user.id(), "Uspjesna prijava");
            return found;
        }
        userDao.registerFailedLogin(user.id(), MAX_ATTEMPTS, LOCK_MINUTES);
        auditDao.log(user.id(), "LOGIN_FAILED", "korisnici", user.id(), "Pogresna lozinka");
        return Optional.empty();
    }
}
