package org.example.controller;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.util.InactivityMonitor;
import org.example.util.InactivityTimeout;
import org.example.util.SceneNavigator;
import org.example.util.Session;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class SessionTimeoutTest {
    private final List<SessionUser> logouts = new ArrayList<>();
    private final CountDownLatch expired = new CountDownLatch(1);
    private Stage stage;
    private PauseTransition timer;
    private AuthUser account;
    private SessionUser original;

    @BeforeAll
    static void startJavaFx() {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
    }

    @AfterAll
    static void stopJavaFx() {
        Platform.exit();
    }

    @BeforeEach
    void signIn() throws Exception {
        User user = new User(1, "Test", "Korisnik", "test", "test@example.com", null, true);
        user.setId(1L);
        account = new AuthUser(user, Role.STUDENT);
        fx(() -> {
            stage = new Stage();
            SceneNavigator.init(stage);
            stage.setScene(new Scene(new VBox(), 800, 520));
            stage.show();
            Session.setCurrentUser(account);
            original = Session.getCurrentUser();
            InactivityMonitor.setOnTimeout(() -> {
                SessionTimeout.expire(logouts::add);
                expired.countDown();
            });
            InactivityMonitor.attach(stage.getScene());
            // Pomjeramo stvarni JavaFX tajmer bez čekanja više minuta.
            var field = InactivityMonitor.class.getDeclaredField("timer");
            field.setAccessible(true);
            timer = (PauseTransition) field.get(null);
        });
    }

    @AfterEach
    void cleanUp() throws Exception {
        fx(() -> {
            Session.clear();
            InactivityMonitor.setOnTimeout(null);
            InactivityMonitor.attach(null);
            SessionTimeout.consumeNotice();
            stage.close();
        });
    }

    @Test
    void inactivityExpiresSessionAndReturnsToLogin() throws Exception {
        fx(() -> {
            assertEquals(Duration.minutes(InactivityTimeout.configuredMinutes()), timer.getDuration());
            assertEquals(Animation.Status.RUNNING, timer.getStatus());
            timer.jumpTo(timer.getDuration().subtract(Duration.millis(100)));
            assertSame(original, Session.getCurrentUser());
        });
        assertTrue(expired.await(10, TimeUnit.SECONDS), "Odjava nije izvršena nakon isteka roka");
        fx(() -> {
            assertNull(Session.getCurrentUser());
            assertEquals(List.of(original), logouts);
            assertNotNull(stage.getScene().lookup("#loginButton"));
            assertEquals(Animation.Status.STOPPED, timer.getStatus());
        });
    }

    @Test
    void keyPressRestartsFullTimeoutAndInvalidatesQueuedLogout() throws Exception {
        fx(() -> {
            timer.jumpTo(timer.getDuration().subtract(Duration.seconds(1)));
            assertTrue(timer.getCurrentTime().greaterThan(Duration.ZERO));
            timer.getOnFinished().handle(new ActionEvent());
            Event.fireEvent(stage.getScene(), new KeyEvent(KeyEvent.KEY_PRESSED, "a", "a",
                    KeyCode.A, false, false, false, false));
            assertEquals(Duration.ZERO, timer.getCurrentTime());
            assertEquals(Animation.Status.RUNNING, timer.getStatus());
        });
        // Ova provjera je u FX redu iza odjave zakazane prije unosa.
        fx(() -> {
            assertSame(original, Session.getCurrentUser());
            assertTrue(logouts.isEmpty());
        });
    }

    @Test
    void queuedLogoutCannotEndNewSessionOfSameAccount() throws Exception {
        fx(() -> {
            timer.getOnFinished().handle(new ActionEvent());
            Session.clear();
            Session.setCurrentUser(account);
        });
        fx(() -> {
            assertEquals(original, Session.getCurrentUser());
            assertNotSame(original, Session.getCurrentUser());
            assertTrue(logouts.isEmpty());
        });
    }

    @Test
    void expirationClosesAllOwnedDialogsAndKeepsMainWindowOpen() throws Exception {
        fx(() -> {
            Dialog<ButtonType> first = openDialog();
            Dialog<ButtonType> second = openDialog();
            SessionTimeout.expire(logouts::add);
            assertFalse(first.isShowing());
            assertFalse(second.isShowing());
            assertTrue(stage.isShowing());
        });
    }

    @Test
    void loginDisplaysInactivityNoticeOnlyOnce() throws Exception {
        fx(() -> {
            SessionTimeout.expire(logouts::add);
            Label notice = (Label) stage.getScene().lookup("#errorLabel");
            assertTrue(notice.isVisible());
            assertTrue(notice.isManaged());
            assertEquals("Odjavljeni ste zbog neaktivnosti. Prijavite se ponovo.", notice.getText());

            SceneNavigator.show("login.fxml", "Prijava");
            assertFalse(stage.getScene().lookup("#errorLabel").isVisible());
        });
    }

    private Dialog<ButtonType> openDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.show();
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private static void fx(ThrowingAction action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }
}
