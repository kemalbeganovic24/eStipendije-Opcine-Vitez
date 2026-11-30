package ba.vitez.estipendija.service;

import ba.vitez.estipendija.dao.CandidateDao;
import ba.vitez.estipendija.dao.UserDao;
import ba.vitez.estipendija.model.Role;
import ba.vitez.estipendija.model.User;
import ba.vitez.estipendija.util.AppConfig;
import ba.vitez.estipendija.util.PasswordUtil;

import java.sql.SQLException;

/**
 * Pri pokretanju pravi administratora (i po zelji demo korisnike).
 * Uloge (ADMIN, KOMISIJA, STUDENT) puni schema.sql, a ne aplikacija.
 */
public final class DataInitializer {

    private DataInitializer() {
    }

    public static void ensureAdmin() throws SQLException {
        UserDao dao = new UserDao();
        if (!dao.rolesExist()) {
            throw new IllegalStateException(
                    "Tabela uloge je prazna. Prvo pokreni schema.sql (puni ADMIN, KOMISIJA, STUDENT).");
        }
        if (dao.findByUsername("admin").isEmpty()) {
            String password = AppConfig.get("app.initial-admin-password");
            if (password == null || password.isBlank()) {
                throw new IllegalStateException("Postavi app.initial-admin-password u application.properties.");
            }
            dao.insert(new User(0, "admin", PasswordUtil.hash(password),
                    "Administrator Sistema", "admin@example.local", Role.ADMIN, true));
        }
        if ("true".equalsIgnoreCase(AppConfig.get("app.create-demo-users"))) {
            createIfMissing(dao, "komisija", "Član Komisije", "komisija@example.local", Role.KOMISIJA);
            createIfMissing(dao, "user", "Student Demo", "user@example.local", Role.STUDENT);
        }
    }

    private static void createIfMissing(UserDao dao, String username, String fullName,
                                        String email, Role role) throws SQLException {
        if (dao.findByUsername(username).isEmpty()) {
            long id = dao.insert(new User(0, username, PasswordUtil.hash("12345678"),
                    fullName, email, role, true));
            if (role == Role.STUDENT) {
                new CandidateDao().ensureForUser(id);   // student je ujedno kandidat
            }
        }
    }
}
