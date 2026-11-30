package org.example.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.service.AuthService;
import org.example.util.SceneNavigator;
import org.example.util.Session;
import org.example.util.ThemeManager;

import java.io.IOException;

public class MainController {

    @FXML private Label welcomeLabel;
    @FXML private Button usersItem;

    private final AuthService authService = new AuthService();

    @FXML
    private void initialize() {
        AuthUser user = Session.getCurrentUser();
        welcomeLabel.setText("Dobrodošli, " + user.fullName() + " (" + user.role().displayName() + ")");
        boolean isAdmin = user.role() == Role.ADMIN;
        usersItem.setVisible(isAdmin);
        usersItem.setManaged(isAdmin);
    }

    @FXML
    private void onToggleTheme() {
        ThemeManager.toggle(welcomeLabel.getScene());
    }

    @FXML
    private void onLogout() throws IOException {
        AuthUser user = Session.getCurrentUser();
        Session.clear();
        if (user != null) {
            Thread t = new Thread(() -> {
                try {
                    authService.logout(user);
                } catch (Exception ignored) {
                    // odjava ne smije pasti zbog audit loga
                }
            }, "logout-audit");
            t.setDaemon(true);
            t.start();
        }
        SceneNavigator.show("login.fxml", "Prijava");
    }
}
