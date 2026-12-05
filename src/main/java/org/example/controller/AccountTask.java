package org.example.controller;

import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.Label;
import org.example.model.AuthUser;
import org.example.util.Session;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class AccountTask {

    private AccountTask() {
    }

    static <T> void run(Node form, Label status, Callable<T> operation, Consumer<T> onSuccess) {
        AuthUser actor = Session.getCurrentUser();
        form.setDisable(true);
        message(status, "Molimo sačekajte…", false);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                if (Session.getCurrentUser() != actor) {
                    throw new SecurityException("Sesija više nije aktivna.");
                }
                return operation.call();
            }
        };
        task.setOnSucceeded(event -> {
            form.setDisable(false);
            if (Session.getCurrentUser() == actor) {
                message(status, "", false);
                onSuccess.accept(task.getValue());
            }
        });
        task.setOnFailed(event -> {
            form.setDisable(false);
            if (Session.getCurrentUser() == actor) {
                Throwable error = task.getException();
                String text = error instanceof IllegalArgumentException || error instanceof SecurityException
                        ? error.getMessage() : "Radnja nije uspjela. Provjerite vezu s bazom i pokušajte ponovo.";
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
