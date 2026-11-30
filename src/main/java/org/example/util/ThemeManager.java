package org.example.util;

import javafx.scene.Scene;

import java.util.Objects;

public class ThemeManager {

    private static boolean dark = false;

    private ThemeManager() {
    }

    public static void apply(Scene scene) {
        scene.getStylesheets().setAll(
                resource("/css/base.css"),
                resource(dark ? "/css/theme-dark.css" : "/css/theme-light.css"));
    }

    public static void toggle(Scene scene) {
        dark = !dark;
        apply(scene);
    }

    private static String resource(String path) {
        return Objects.requireNonNull(ThemeManager.class.getResource(path), path).toExternalForm();
    }
}
