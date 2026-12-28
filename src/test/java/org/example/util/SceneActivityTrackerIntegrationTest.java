package org.example.util;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("integration")
@EnabledIfSystemProperty(named = "estipendija.test.session.ui", matches = "true")
class SceneActivityTrackerIntegrationTest {

    @Test
    void tracksDialogInputAndNewScenesWithoutDuplicateOrSyntheticActivity() throws Exception {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
        try {
            FutureTask<Void> task = new FutureTask<>(() -> {
                Stage stage = new Stage();
                Dialog<ButtonType> dialog = new Dialog<>();
                try {
                    List<Boolean> activity = new ArrayList<>();
                    SceneActivityTracker tracker = new SceneActivityTracker(activity::add);
                    TextField mainInput = new TextField();
                    Scene mainScene = new Scene(new VBox(mainInput), 300, 200);
                    stage.setScene(mainScene);
                    stage.show();
                    tracker.start(); // Covers windows already showing.
                    tracker.start();
                    tracker.track(mainScene);
                    press(mainInput);
                    assertEquals(List.of(true), activity);

                    TextField dialogInput = new TextField();
                    dialog.initOwner(stage);
                    dialog.getDialogPane().setContent(dialogInput);
                    dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
                    dialog.show();
                    assertEquals(List.of(true), activity, "Showing a window is not user activity");
                    press(dialogInput);
                    assertEquals(List.of(true, true), activity);
                    dialog.close();
                    dialog.show();
                    press(dialogInput);
                    assertEquals(List.of(true, true, true), activity);

                    TextField replacement = new TextField();
                    stage.setScene(new Scene(new VBox(replacement), 300, 200));
                    press(replacement);
                    assertEquals(List.of(true, true, true, true), activity);
                } finally {
                    dialog.close();
                    stage.close();
                }
                return null;
            });
            Platform.runLater(task);
            task.get(20, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }

    private static void press(TextField field) {
        Event.fireEvent(field, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.A,
                false, false, false, false));
    }
}
