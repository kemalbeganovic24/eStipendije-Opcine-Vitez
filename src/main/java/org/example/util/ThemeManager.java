package org.example.util;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;

import java.util.List;
import java.util.Objects;

public class ThemeManager {

    private static final String DARK_THEME = "dark-theme";
    private static final List<String> STYLESHEETS = List.of(
            resource("/css/base.css"), resource("/css/theme-light.css"), resource("/css/theme-dark.css"));
    private static boolean dark = false;

    private ThemeManager() {
    }

    public static void apply(Scene scene) {
        scene.getStylesheets().setAll(STYLESHEETS);
        applyPalette(scene.getRoot());
    }

    public static void apply(DialogPane dialog) {
        dialog.getStylesheets().setAll(STYLESHEETS);
        applyPalette(dialog);
    }

    public static void configureToggle(Button button) {
        button.setText(nextTheme());
        button.setOnAction(event -> {
            dark = !dark;
            Parent root = button.getScene().getRoot();
            // JavaFX caches the scroll viewport as a bitmap, including the previous palette.
            root.lookupAll(".scroll-pane > .viewport").forEach(viewport -> viewport.setCache(false));
            applyPalette(root);
            button.setText(nextTheme());
        });
    }

    private static String nextTheme() {
        return dark ? "Svijetla tema" : "Tamna tema";
    }

    private static void applyPalette(Parent root) {
        if (dark) {
            if (!root.getStyleClass().contains(DARK_THEME)) {
                root.getStyleClass().add(DARK_THEME);
            }
        } else {
            root.getStyleClass().remove(DARK_THEME);
        }
    }

    private static String resource(String path) {
        return Objects.requireNonNull(ThemeManager.class.getResource(path), path).toExternalForm();
    }
}
