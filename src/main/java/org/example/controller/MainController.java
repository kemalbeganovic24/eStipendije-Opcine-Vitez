package org.example.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.service.AuthService;
import org.example.util.SceneNavigator;
import org.example.util.Session;
import org.example.util.ThemeManager;

import java.io.IOException;

public class MainController {

    @FXML private Label welcomeLabel;
    @FXML private Label welcomeRole;
    @FXML private Label navigationStatus;
    @FXML private Button homeItem;
    @FXML private Button usersItem;
    @FXML private Button profileItem;
    @FXML private Button themeButton;
    @FXML private StackPane content;
    @FXML private Node home;

    private final AuthService authService = new AuthService();
    private Button activeItem;

    @FXML
    private void initialize() {
        AuthUser user = Session.getCurrentUser();
        welcomeLabel.setText("Dobrodošli, " + user.fullName());
        welcomeRole.setText(user.role().displayName());
        ThemeManager.configureToggle(themeButton);
        boolean isAdmin = user.role() == Role.ADMIN;
        usersItem.setVisible(isAdmin);
        usersItem.setManaged(isAdmin);
        activeItem = homeItem;
    }

    @FXML
    private void onHome() {
        setPage(homeItem, home);
    }

    @FXML
    private void onUsers() {
        if (Session.getCurrentUser().role() == Role.ADMIN) {
            loadPage(usersItem, "users.fxml");
        }
    }

    @FXML
    private void onProfile() {
        loadPage(profileItem, "profile.fxml");
    }

    private void loadPage(Button item, String view) {
        if (item == activeItem) {
            return;
        }
        try {
            Node page = FXMLLoader.load(getClass().getResource("/view/" + view));
            setPage(item, page);
        } catch (IOException exception) {
            AccountTask.message(navigationStatus, "Ekran nije dostupan.", true);
        }
    }

    private void setPage(Button item, Node page) {
        content.getChildren().setAll(page);
        activeItem.getStyleClass().remove("active");
        activeItem = item;
        activeItem.getStyleClass().add("active");
        AccountTask.message(navigationStatus, "", false);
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
