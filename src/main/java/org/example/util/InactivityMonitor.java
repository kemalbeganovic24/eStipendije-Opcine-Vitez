package org.example.util;

import javafx.animation.PauseTransition;
import javafx.scene.Scene;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.util.Duration;

public final class InactivityMonitor {

    private static final long THROTTLE_NANOS = 1_000_000_000L;

    private static PauseTransition timer;
    private static Runnable onTimeout = () -> { };
    private static long lastReset;

    private InactivityMonitor() {
    }

    public static void setOnTimeout(Runnable action) {
        onTimeout = action == null ? () -> { } : action;
    }

    public static void attach(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, event -> touch(false));
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> touch(true));
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> touch(true));
        scene.addEventFilter(ScrollEvent.SCROLL, event -> touch(false));
        touch(true);
    }

    private static void touch(boolean force) {
        if (Session.getCurrentUser() == null) {
            if (timer != null) {
                timer.stop();
            }
            return;
        }
        long now = System.nanoTime();
        if (!force && timer != null && now - lastReset < THROTTLE_NANOS) {
            return;
        }
        lastReset = now;
        if (timer == null) {
            timer = new PauseTransition();
            timer.setOnFinished(event -> {
                if (Session.getCurrentUser() != null) {
                    onTimeout.run();
                }
            });
        }
        timer.setDuration(Duration.minutes(InactivityTimeout.configuredMinutes()));
        timer.playFromStart();
    }
}
