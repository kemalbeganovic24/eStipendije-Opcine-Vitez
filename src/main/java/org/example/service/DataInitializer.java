package org.example.service;

import org.example.dao.UserDao;
import org.example.model.Role;
import org.example.util.AppConfig;
import org.example.util.PasswordUtil;

import java.sql.SQLException;

public class DataInitializer {

    private DataInitializer() {
    }

    public static void ensureAdmin() throws SQLException {
        UserDao dao = new UserDao();
        if (!dao.rolesExist()) {
            throw new IllegalStateException(
                    "Tabela uloge je prazna. Prvo pokreni db/schema.sql (puni ADMIN, KOMISIJA, STUDENT).");
        }
        if (dao.adminExists()) {
            return;
        }
        String password = AppConfig.get("app.initial-admin-password");
        if (password == null || password.length() < 8) {
            throw new IllegalStateException(
                    "Ne postoji nijedan administrator. Postavi varijablu okruženja "
                            + "APP_INITIAL_ADMIN_PASSWORD (najmanje 8 znakova) ili pokreni db/seed.sql.");
        }
        dao.insert("Administrator", "Sistema", "admin", "admin@example.local",
                PasswordUtil.hash(password), Role.ADMIN);
    }
}
