package org.example.controller;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.example.model.AuthUser;
import org.example.service.AccountLockedException;
import org.example.service.AuthService;
import org.example.util.SceneNavigator;
import org.example.util.Session;
import org.example.util.ThemeManager;

import java.io.IOException;
import java.util.Optional;

public class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Button loginButton;
    @FXML private Button registerButton;
    @FXML private Button themeButton;

    private final AuthService authService = new AuthService();

    @FXML
    private void initialize() {
        ThemeManager.configureToggle(themeButton);
        String notice = SessionTimeout.consumeNotice();
        if (notice != null) {
            showError(notice);
        }
    }

    @FXML
    private void onLogin() {
        String username = usernameField.getText();
        String password = passwordField.getText();
        if (username == null || username.isBlank()) {
            showError("Unesite korisničko ime.");
            usernameField.requestFocus();
            return;
        }
        if (password == null || password.isBlank()) {
            showError("Unesite lozinku.");
            passwordField.requestFocus();
            return;
        }

        loginButton.setDisable(true);
        registerButton.setDisable(true);
        Task<Optional<AuthUser>> task = new Task<>() {
            @Override
            protected Optional<AuthUser> call() throws Exception {
                return authService.login(username, password);
            }
        };
        task.setOnSucceeded(e -> {
            loginButton.setDisable(false);
            registerButton.setDisable(false);
            Optional<AuthUser> result = task.getValue();
            if (result.isPresent()) {
                Session.setCurrentUser(result.get());
                passwordField.clear();
                try {
                    SceneNavigator.show("main.fxml", "Početna");
                } catch (IOException ex) {
                    Session.clear();
                    showError("Greška pri otvaranju glavnog prozora.");
                }
            } else {
                showError("Pogrešno korisničko ime ili lozinka.");
            }
        });
        task.setOnFailed(e -> {
            loginButton.setDisable(false);
            registerButton.setDisable(false);
            Throwable cause = task.getException();
            if (cause instanceof AccountLockedException) {
                showError(cause.getMessage());
            } else {
                showError("Baza podataka nije dostupna. Pokušajte ponovo.");
            }
        });
        Thread thread = new Thread(task, "login-task");
        thread.setDaemon(true);
        thread.start();
    }

    private void showError(String message) {
        AccountTask.message(errorLabel, message, true);
    }

    @FXML
    private void onRegister() {
        try {
            SceneNavigator.show("registration.fxml", "Registracija studenta");
        } catch (IOException exception) {
            showError("Ekran za registraciju nije dostupan.");
        }
    }

    void showRegistered(String username) {
        usernameField.setText(username);
        AccountTask.success(errorLabel, "Račun je kreiran. Prijavite se za nastavak.");
        passwordField.requestFocus();
    }
}
