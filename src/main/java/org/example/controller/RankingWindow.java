package org.example.controller;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.example.dao.RankingDao.Row;
import org.example.service.RankingPdf;
import org.example.util.InactivityMonitor;
import org.example.util.ThemeManager;

import java.io.File;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

final class RankingWindow {
    private final Stage stage = new Stage();
    private final Label message = new Label();
    private final TextField documentNumber = new TextField();
    private final String title;
    private final List<String> info;
    private final List<Row> rows;
    private final String fileName;

    static void show(Window owner, String title, List<String> info, List<Row> rows, String fileName) {
        new RankingWindow(owner, title, info, rows, fileName).stage.show();
    }

    private RankingWindow(Window owner, String title, List<String> info, List<Row> rows, String fileName) {
        this.title = title;
        this.info = info;
        this.rows = rows;
        this.fileName = fileName;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(title);
        stage.setMinWidth(760);
        stage.setMinHeight(480);

        Label heading = new Label(title);
        heading.getStyleClass().add("page-title");
        VBox texts = new VBox(4, heading);
        for (String line : info) {
            texts.getChildren().add(new Label(line));
        }
        stage.getIcons().add(new Image(RankingWindow.class.getResourceAsStream("/img/ikonalogo.png")));
        ImageView logoView = new ImageView(
                new Image(RankingWindow.class.getResourceAsStream("/img/grb-opcina-vitez-crna.png")));
        logoView.setFitHeight(64);
        logoView.setPreserveRatio(true);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, texts, spacer, logoView);
        header.setAlignment(Pos.CENTER_LEFT);

        TableView<Row> table = new TableView<>(FXCollections.observableArrayList(rows));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(column("Poz.", 60, r -> Integer.toString(r.position())));
        table.getColumns().add(column("Student", 190, r -> r.lastName() + " " + r.firstName()));
        table.getColumns().add(column("Fakultet", 200, r -> r.faculty() == null ? "" : r.faculty()));
        table.getColumns().add(column("Bodovi", 85, r -> number(r.total())));
        table.getColumns().add(column("Prosjek", 80, r -> number(r.average())));
        table.getColumns().add(column("Prihod po članu", 125, r -> number(r.incomePerMember())));
        table.getColumns().add(column("God.", 60, r -> r.studyYear() == null ? "" : r.studyYear().toString()));
        table.getColumns().add(column("Status", 110, r -> RankingPdf.result(r.status())));
        table.getColumns().add(column("Izjednačenje", 185, r -> RankingPdf.tie(r.tieBreaker())));
        table.getColumns().add(column("Protokol", 170, r -> r.protocol() == null ? "" : r.protocol()));
        VBox.setVgrow(table, Priority.ALWAYS);

        message.setWrapText(true);
        message.getStyleClass().add("status-message");
        message.setVisible(false);
        message.setManaged(false);

        documentNumber.setPromptText("Broj akta, npr. 01-1-34-1-386/25-2");
        documentNumber.setPrefWidth(300);
        Label numberLabel = new Label("Broj:");
        Button download = new Button("Preuzmi PDF");
        download.getStyleClass().add("primary");
        download.setOnAction(event -> onDownload());
        Button close = new Button("Zatvori");
        close.setOnAction(event -> stage.close());
        HBox actions = new HBox(10, message, new Region(), numberLabel, documentNumber, download, close);
        HBox.setHgrow(actions.getChildren().get(1), Priority.ALWAYS);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(12, header, table, actions);
        root.setPadding(new Insets(18));
        Scene scene = new Scene(root, 1020, 620);
        ThemeManager.apply(scene);
        stage.setScene(scene);
        InactivityMonitor.attach(scene);
    }

    private void onDownload() {
        String number = documentNumber.getText().strip();
        if (!number.isEmpty() && (!number.matches("[\\p{L}0-9][\\p{L}0-9 ./_-]*")
                || number.codePoints().noneMatch(Character::isDigit))) {
            AccountTask.message(message, "Unesite broj akta, npr. 01-1-34-1-386/25-2, ili ostavite polje prazno.", true);
            documentNumber.requestFocus();
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Spremi rang-listu");
        chooser.setInitialFileName(fileName);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokument", "*.pdf"));
        File target = chooser.showSaveDialog(stage);
        if (target == null) {
            return;
        }
        try {
            File file = target.getName().toLowerCase().endsWith(".pdf") ? target
                    : new File(target.getParentFile(), target.getName() + ".pdf");
            RankingPdf.write(file.toPath(), title, documentNumber.getText(), info, rows);
            AccountTask.success(message, "PDF je sačuvan: " + file.getName());
        } catch (Exception error) {
            AccountTask.message(message, "PDF nije sačuvan. Provjerite lokaciju i pokušajte ponovo.", true);
        }
    }

    private static TableColumn<Row, String> column(String name, double width, Function<Row, String> value) {
        TableColumn<Row, String> column = new TableColumn<>(name);
        column.setPrefWidth(width);
        column.setCellValueFactory(data -> new SimpleStringProperty(value.apply(data.getValue())));
        return column;
    }

    private static String number(BigDecimal value) {
        return value == null ? "—" : value.toPlainString().replace('.', ',');
    }
}
