package org.example;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.example.controller.SessionTimeout;
import org.example.service.DataInitializer;
import org.example.util.InactivityMonitor;
import org.example.util.SceneNavigator;

public class Main extends Application {

    @Override
    public void start(Stage stage) throws Exception {
        SceneNavigator.init(stage);
        InactivityMonitor.setOnTimeout(SessionTimeout::expire);
        InactivityMonitor.observeWindows();
        stage.getIcons().add(new Image(Main.class.getResourceAsStream("/img/ikonalogo.png")));
        try {
            DataInitializer.ensureAdmin();
        } catch (Exception e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setHeaderText("Greška pri pokretanju");
            alert.setContentText("Aplikacija se ne može spojiti na bazu ili baza nije pripremljena. "
                    + "Detalji su ispod (kopiraj ih ako trebaš pomoć).");
            TextArea details = new TextArea(describe(e));
            details.setEditable(false);
            details.setWrapText(true);
            details.setPrefRowCount(10);
            alert.getDialogPane().setExpandableContent(details);
            alert.getDialogPane().setExpanded(true);
            alert.showAndWait();
            Platform.exit();
            return;
        }
        SceneNavigator.show("login.fxml", "Prijava");
    }

    /** Cijeli lanac uzroka (klasa + poruka), jer prva poruka često nije pravi razlog. */
    private static String describe(Throwable e) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            sb.append(t.getClass().getSimpleName()).append(": ").append(t.getMessage()).append('\n');
            if (t.getCause() == t) {
                break;
            }
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
