package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.example.model.SessionUser;
import org.example.service.ApplicationImportService;
import org.example.service.ApplicationImportService.Preview;
import org.example.service.ApplicationImportService.Result;
import org.example.service.ApplicationImportService.Row;
import org.example.service.ApplicationImportService.Target;
import org.example.util.ThemeManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

final class ApplicationImportDialog {
    private final SessionUser actor;
    private final ApplicationImportService service;
    private final Dialog<ButtonType> dialog = new Dialog<>();
    private final ComboBox<Target> target = new ComboBox<>();
    private final Label status = new Label();
    private final Label summary = new Label();
    private final TableView<Row> table = new TableView<>();
    private final Button save;
    private Preview preview;

    ApplicationImportDialog(SessionUser actor, ApplicationImportService service) {
        this.actor = actor;
        this.service = service;
        dialog.setTitle("Uvoz prijava iz CSV-a ili Excela");
        dialog.setResizable(true);
        var pane = dialog.getDialogPane();
        var submit = new ButtonType("Uvezi nacrte", ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(submit, ButtonType.CANCEL);
        ((Button) pane.lookupButton(ButtonType.CANCEL)).setText("Odustani");
        save = (Button) pane.lookupButton(submit);
        save.getStyleClass().add("primary");
        save.setDisable(true);
        dialog.setOnCloseRequest(event -> {
            if (pane.isDisabled()) event.consume();
        });

        target.setPromptText("Odaberite otvoreni konkurs i kategoriju");
        target.setMaxWidth(Double.MAX_VALUE);
        target.setOnAction(event -> reset());
        var browse = new Button("Odaberi datoteku");
        browse.getStyleClass().add("primary");
        browse.disableProperty().bind(target.valueProperty().isNull());
        browse.setOnAction(event -> choose());
        var excel = new Button("Excel predložak");
        excel.setOnAction(event -> template("xlsx"));
        var csv = new Button("CSV predložak");
        csv.setOnAction(event -> template("csv"));

        column("Red", 55, row -> Integer.toString(row.number()));
        column("Kandidat", 155, Row::name);
        column("Korisničko ime", 140, Row::username);
        column("Fakultet", 185, Row::faculty);
        column("Prosjek", 90, row -> row.average().toPlainString().replace('.', ','));
        column("Račun", 110, row -> row.newAccount() ? "Novi" : "Postojeći");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Odaberite datoteku za pregled prijava."));
        table.setPrefHeight(205);
        var note = new Label("Jedna datoteka vrijedi za jednu kategoriju. Predlošci sadrže tri probna reda. "
                + "Uvoz čuva postojeće profile. Studenti dopunjavaju nacrte i podnose prijave.");
        note.setWrapText(true);
        note.getStyleClass().add("secondary");
        status.setWrapText(true);
        status.getStyleClass().add("status-message");
        summary.setWrapText(true);
        var body = new VBox(10, new Label("Konkurs i kategorija"), target, note,
                new HBox(8, browse, excel, csv), summary, table, status);
        body.setPrefWidth(755);
        VBox.setVgrow(table, javafx.scene.layout.Priority.ALWAYS);
        pane.setContent(body);
        ThemeManager.apply(pane);
    }

    void show(Window owner, List<Target> targets, Long selected, BiConsumer<Target, Result> imported) {
        dialog.initOwner(owner);
        target.getItems().setAll(targets);
        var matches = targets.stream().filter(t -> selected == null || selected == t.competitionId()).toList();
        if (matches.size() == 1) target.setValue(matches.getFirst());
        reset();
        if (targets.isEmpty()) {
            AccountTask.message(status, "Nema otvorenih konkursa s aktivnom kategorijom za uvoz.", true);
        }
        save.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            var batch = preview;
            var destination = target.getValue();
            if (batch == null) return;
            AccountTask.run(dialog.getDialogPane(), status, () -> service.save(actor, batch), result -> {
                dialog.close();
                imported.accept(destination, result);
            });
        });
        dialog.showAndWait();
    }

    private void column(String title, int width, Function<Row, String> value) {
        var column = new TableColumn<Row, String>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
        table.getColumns().add(column);
    }

    private void reset() {
        preview = null;
        table.getItems().clear();
        save.setDisable(true);
        summary.setText("CSV (UTF-8), XLSX ili XLS. Najviše 500 redova i 5 MB.");
        AccountTask.message(status, "", false);
    }

    private void choose() {
        var chooser = new FileChooser();
        chooser.setTitle("Odaberite prijave za uvoz");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV ili Excel", "*.csv", "*.xlsx", "*.xls"));
        var file = chooser.showOpenDialog(dialog.getDialogPane().getScene().getWindow());
        if (file == null) return;
        reset();
        var selected = target.getValue();
        AccountTask.run(dialog.getDialogPane(), status, () -> service.preview(actor, selected, file.toPath()), batch -> {
            preview = batch;
            var rows = batch.rows();
            table.getItems().setAll(rows);
            summary.setText(file.getName() + "   •   Nacrta za uvoz: " + rows.size()
                    + "   •   Novih računa: " + rows.stream().filter(Row::newAccount).count());
            save.setDisable(false);
        });
    }

    private void template(String extension) {
        var chooser = new FileChooser();
        chooser.setTitle("Spremi predložak s probnim prijavama");
        chooser.setInitialFileName("prijave." + extension);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(extension.toUpperCase(), "*." + extension));
        var file = chooser.showSaveDialog(dialog.getDialogPane().getScene().getWindow());
        if (file == null) return;
        try (var input = getClass().getResourceAsStream("/templates/prijave." + extension)) {
            if (input == null) throw new IOException();
            Files.copy(input, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            AccountTask.success(status, "Predložak je spremljen.");
        } catch (IOException error) {
            AccountTask.message(status, "Predložak nije moguće spremiti na odabrano mjesto.", true);
        }
    }
}
