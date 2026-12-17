package org.example.controller;

import javafx.stage.Stage;
import javafx.stage.Window;
import org.example.model.SessionUser;
import org.example.service.AuthService;
import org.example.util.SceneNavigator;
import org.example.util.Session;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;

/** Odjava zbog neaktivnosti: briše sesiju, zatvara otvorene dijaloge i vraća na prijavu. */
public final class SessionTimeout {

    private static final String NOTICE = "Odjavljeni ste zbog neaktivnosti. Prijavite se ponovo.";
    private static String pendingNotice;

    private SessionTimeout() {
    }

    public static void expire() {
        SessionUser user = Session.getCurrentUser();
        if (user == null) {
            return;
        }
        Session.clear();

        for (Window window : new ArrayList<>(Window.getWindows())) {
            if (window instanceof Stage stage && stage.getOwner() != null) {
                stage.hide();
            }
        }

        Thread audit = new Thread(() -> {
            try {
                new AuthService().logout(user);
            } catch (SQLException exception) {
                // Neuspjeh audit zapisa ne vraća odjavljenu sesiju.
            }
        }, "timeout-audit");
        audit.setDaemon(true);
        audit.start();

        pendingNotice = NOTICE;
        try {
            SceneNavigator.show("login.fxml", "Prijava");
        } catch (IOException exception) {
            pendingNotice = null;
        }
    }

    /** Poruka za ekran prijave; vraća se samo jednom. */
    static String consumeNotice() {
        String notice = pendingNotice;
        pendingNotice = null;
        return notice;
    }
}
