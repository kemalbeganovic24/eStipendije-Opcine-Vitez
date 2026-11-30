package ba.vitez.estipendija.controller;

import ba.vitez.estipendija.model.User;
import ba.vitez.estipendija.service.AccountLockedException;
import ba.vitez.estipendija.service.AuthService;
import ba.vitez.estipendija.util.SceneNavigator;
import ba.vitez.estipendija.util.Session;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import java.io.IOException;
import java.util.Optional;

public class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Button loginButton;

    private final AuthService authService = new AuthService();

    @FXML
    private void onLogin() {
        String username = usernameField.getText();
        String password = passwordField.getText();
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            showError("Unesite korisničko ime i lozinku.");
            return;
        }

        loginButton.setDisable(true);
        Task<Optional<User>> task = new Task<>() {
            @Override
            protected Optional<User> call() throws Exception {
                return authService.login(username, password);
            }
        };
        task.setOnSucceeded(e -> {
            loginButton.setDisable(false);
            Optional<User> result = task.getValue();
            if (result.isPresent()) {
                Session.setCurrentUser(result.get());
                passwordField.clear();
                try {
                    SceneNavigator.show("main.fxml", "Početna");
                } catch (IOException ex) {
                    showError("Greška pri otvaranju glavnog prozora.");
                }
            } else {
                showError("Pogrešno korisničko ime ili lozinka.");
            }
        });
        task.setOnFailed(e -> {
            loginButton.setDisable(false);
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
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }
}
