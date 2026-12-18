package org.example.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.service.KorisnikService;
import org.example.util.SceneNavigator;
import org.example.util.Session;

import java.io.IOException;

public class ProfileController {

    @FXML private Label fullName;
    @FXML private Label username;
    @FXML private Label email;
    @FXML private Label role;
    @FXML private Button openCandidate;
    @FXML private VBox passwordForm;
    @FXML private PasswordField currentPassword;
    @FXML private PasswordField newPassword;
    @FXML private PasswordField confirmPassword;
    @FXML private Label passwordStatus;

    private final KorisnikService users = new KorisnikService();

    @FXML
    private void initialize() {
        SessionUser actor = Session.getCurrentUser();
        if (actor == null) {
            throw new SecurityException("Sesija nije aktivna. Prijavite se ponovo.");
        }
        fullName.setText(actor.fullName());
        username.setText(actor.korisnickoIme());
        email.setText(actor.email());
        role.setText(actor.role().displayName());

        boolean isStudent = actor.role() == Role.STUDENT;
        openCandidate.setVisible(isStudent);
        openCandidate.setManaged(isStudent);
    }

    void setOnOpenCandidate(Runnable action) {
        openCandidate.setOnAction(event -> action.run());
    }

    @FXML
    private void onChangePassword() {
        String current = currentPassword.getText();
        String replacement = newPassword.getText();

        if (!replacement.equals(confirmPassword.getText())) {
            AccountTask.message(
                    passwordStatus,
                    "Lozinke se ne podudaraju.",
                    true
            );
            return;
        }

        SessionUser actor = Session.getCurrentUser();

        AccountTask.run(passwordForm, passwordStatus, () -> {
            users.changeOwnPassword(current, replacement);
            return null;
        }, ignored -> {
            currentPassword.clear();
            newPassword.clear();
            confirmPassword.clear();

            if (Session.clearIfCurrent(actor)) {
                try {
                    SceneNavigator.show("login.fxml", "Prijava");
                } catch (IOException exception) {
                    AccountTask.message(
                            passwordStatus,
                            "Lozinka je promijenjena. "
                                    + "Odjavljeni ste. "
                                    + "Ponovo otvorite aplikaciju za prijavu.",
                            true
                    );
                }
            }
        });
    }
}
