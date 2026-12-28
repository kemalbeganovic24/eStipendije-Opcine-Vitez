package org.example.util;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.util.Duration;
import org.example.model.SessionUser;

public final class InactivityMonitor {

    private static final long THROTTLE_NANOS = 1_000_000_000L;

    private static final SceneActivityTracker ACTIVITY = new SceneActivityTracker(InactivityMonitor::touch);

    private static PauseTransition timer;
    private static SessionUser monitoredSession;
    private static Runnable onTimeout = () -> { };
    private static long lastReset;

    private InactivityMonitor() {
    }

    public static void setOnTimeout(Runnable action) {
        onTimeout = action == null ? () -> { } : action;
    }

    public static void observeWindows() {
        ACTIVITY.start();
    }

    public static void attach(Scene scene) {
        ACTIVITY.track(scene);
        touch(true);
    }

    private static void touch(boolean force) {
        SessionUser current = Session.getCurrentUser();
        if (current == null) {
            monitoredSession = null;
            if (timer != null) {
                timer.stop();
            }
            return;
        }
        long now = System.nanoTime();
        if (!force && current == monitoredSession && timer != null && now - lastReset < THROTTLE_NANOS) {
            return;
        }
        monitoredSession = current;
        lastReset = now;
        if (timer == null) {
            timer = new PauseTransition();
            timer.setOnFinished(event -> {
                SessionUser expected = monitoredSession;
                long expectedReset = lastReset;
                // Odgođena odjava ne smije prekinuti novu ili upravo osvježenu sesiju.
                Platform.runLater(() -> {
                    if (Session.isCurrent(expected) && expectedReset == lastReset) {
                        onTimeout.run();
                    }
                });
            });
        }
        timer.setDuration(Duration.minutes(InactivityTimeout.configuredMinutes()));
        timer.playFromStart();
    }
}
