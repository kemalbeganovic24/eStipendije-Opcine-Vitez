package org.example.util;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class SceneNavigator {

    private static Stage stage;

    private SceneNavigator() {
    }

    public static void init(Stage primaryStage) {
        stage = primaryStage;
        stage.setMinWidth(800);
        stage.setMinHeight(520);
    }

    public static <T> T show(String fxmlFile, String title) throws IOException {
        FXMLLoader loader = new FXMLLoader(SceneNavigator.class.getResource("/view/" + fxmlFile));
        Parent root = loader.load();
        Scene scene = new Scene(root, 1100, 700);
        ThemeManager.apply(scene);
        InactivityMonitor.attach(scene);
        stage.setTitle("eStipendija Vitez - " + title);
        stage.setScene(scene);
        stage.show();
        return loader.getController();
    }
}
