package org.example.controller;

import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.Label;
import org.example.model.SessionUser;
import org.example.util.Session;
import org.example.service.SessionService;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import org.example.util.SceneNavigator;
import java.io.IOException;

final class AccountTask {

    private AccountTask() {}
    private static final AccountTaskGuard guard =
            new AccountTaskGuard(new SessionService());

    static <T> void runPublic(
            Node form,
            Label status,
            Callable<T> operation,
            Consumer<T> onSuccess
    ) {
        runTask(form, status, operation, onSuccess, false);
    }


    static <T> void run(
            Node form,
            Label status,
            Callable<T> operation,
            Consumer<T> onSuccess
    ) {
        runTask(form, status, operation, onSuccess, true);
    }

    private static <T> void runTask(
            Node form,
            Label status,
            Callable<T> operation,
            Consumer<T> onSuccess,
            boolean requiresSession
    ) {
        SessionUser actor = Session.getCurrentUser();

        if (!requiresSession && actor != null) {
            throw new SecurityException("Registracija nije dostupna tokom aktivne sesije.");
        }

        form.setDisable(true);
        message(status, "Molimo sačekajte…", false);

        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                guard.requireAllowed(actor, requiresSession);
                return operation.call();
            }
        };

        task.setOnSucceeded(event -> {
            form.setDisable(false);

            boolean stillValid = requiresSession
                    ? Session.isCurrent(actor)
                    : Session.getCurrentUser() == null;

            if (stillValid) {
                message(status, "", false);
                onSuccess.accept(task.getValue());
            }
        });


        task.setOnFailed(event -> {
            form.setDisable(false);

            Throwable error = task.getException();

            if (AccountTaskAccess.shouldReturnToLogin(
                    requiresSession, actor, error)) {
                try {
                    SceneNavigator.show("login.fxml", "Prijava");
                } catch (IOException exception) {
                    message(
                            status,
                            "Vaša sesija više nije važeća. Prijavite se ponovo.",
                            true
                    );
                }
                return;
            }

            boolean stillValid = requiresSession
                    ? Session.isCurrent(actor)
                    : Session.getCurrentUser() == null;

            if (stillValid) {
                String text = error instanceof IllegalArgumentException
                        || error instanceof SecurityException
                        ? error.getMessage()
                        : "Radnja nije uspjela. Provjerite vezu s bazom i pokušajte ponovo.";

                message(status, text, true);
            }
        });
        Thread worker = new Thread(task, "account-task");
        worker.setDaemon(true);
        worker.start();
    }


    static void message(Label label, String text, boolean error) {
        label.setText(text);
        label.getStyleClass().removeAll("error", "success");
        if (error) {
            label.getStyleClass().add("error");
        }
        if (label.getStyleClass().contains("status-message")) {
            label.setVisible(!text.isEmpty());
            label.setManaged(!text.isEmpty());
        }
    }

    static void success(Label label, String text) {
        message(label, text, false);
        label.getStyleClass().add("success");
    }
}
