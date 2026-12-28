package org.example.util;

import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.stage.Window;

import java.util.function.Consumer;

/** Prati stvarni korisnički unos u svim JavaFX prozorima, na FX threadu. */
final class SceneActivityTracker {

    private final Object marker = new Object();
    private final Consumer<Boolean> onActivity;
    private final ChangeListener<Scene> sceneListener =
            (observable, previous, current) -> track(current);
    private boolean started;

    SceneActivityTracker(Consumer<Boolean> onActivity) {
        this.onActivity = onActivity;
    }

    void start() {
        if (started) {
            return;
        }
        started = true;
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window window : change.getRemoved()) {
                    window.sceneProperty().removeListener(sceneListener);
                }
                for (Window window : change.getAddedSubList()) {
                    observe(window);
                }
            }
        });
        Window.getWindows().forEach(this::observe);
    }

    private void observe(Window window) {
        window.sceneProperty().addListener(sceneListener);
        track(window.getScene());
    }

    void track(Scene scene) {
        // Marker pripada sceni: nema globalne kolekcije koja zadržava zatvorene dijaloge.
        if (scene == null || scene.getProperties().putIfAbsent(marker, Boolean.TRUE) != null) {
            return;
        }
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, event -> onActivity.accept(false));
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> onActivity.accept(false));
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> onActivity.accept(true));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> onActivity.accept(true));
        scene.addEventFilter(ScrollEvent.SCROLL, event -> onActivity.accept(false));
        scene.addEventFilter(TouchEvent.TOUCH_PRESSED, event -> onActivity.accept(true));
        scene.addEventFilter(TouchEvent.TOUCH_MOVED, event -> onActivity.accept(false));
    }
}
