package org.example.util;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
class ThemeManagerIntegrationTest {
    @Test
    void themeFollowsNavigationAndCanBeReappliedToAnExistingDialog() throws Exception {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
        try {
            var task = new FutureTask<Void>(() -> {
                var login = screen("login");
                var username = (TextField) login.lookup("#usernameField");
                username.setText("test.student");
                var toggle = (Button) login.lookup("#themeButton");
                assertEquals("Tamna tema", toggle.getText());
                assertBackground((Region) login.getRoot(), "#f3f5fa");
                toggle.fire();
                assertEquals("Svijetla tema", toggle.getText());
                assertBackground((Region) login.getRoot(), "#111b2b");
                assertEquals("test.student", username.getText());

                var registration = screen("registration");
                assertBackground((Region) registration.getRoot(), "#111b2b");
                var dialog = new DialogPane();
                new Scene(dialog);
                ThemeManager.apply(dialog);
                ThemeManager.apply(dialog);
                assertEquals(3, dialog.getStylesheets().stream().distinct().count());
                assertEquals(3, dialog.getStylesheets().size());
                assertEquals(1, dialog.getStyleClass().stream().filter("dark-theme"::equals).count());
                assertBackground(dialog, "#192639");

                var secondToggle = (Button) registration.lookup("#themeButton");
                assertEquals("Svijetla tema", secondToggle.getText());
                secondToggle.fire();
                ThemeManager.apply(dialog);
                assertFalse(dialog.getStyleClass().contains("dark-theme"));
                assertBackground(dialog, "#ffffff");
                assertBackground((Region) registration.getRoot(), "#f3f5fa");
                assertBackground((Region) screen("login").getRoot(), "#f3f5fa");
                return null;
            });
            Platform.runLater(task);
            task.get(30, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }

    private Scene screen(String name) throws IOException {
        var scene = new Scene(FXMLLoader.load(getClass().getResource("/view/" + name + ".fxml")));
        ThemeManager.apply(scene);
        return scene;
    }

    private static void assertBackground(Region region, String color) {
        region.applyCss();
        assertEquals(Color.web(color), region.getBackground().getFills().getFirst().getFill());
    }
}
