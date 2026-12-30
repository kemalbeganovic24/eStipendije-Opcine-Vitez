package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.example.dao.BackupDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusBackupa;
import org.example.service.Authorization;
import org.example.service.BackupService;
import org.example.util.DateTimes;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

/** Izrada backupa (izvoz podataka u fajl) i evidencija backup zadataka (samo administrator). */
public final class BackupController {
    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Button backupButton;
    @FXML private TableView<BackupDao.Row> table;
    @FXML private TableColumn<BackupDao.Row, String> startedColumn;
    @FXML private TableColumn<BackupDao.Row, String> userColumn;
    @FXML private TableColumn<BackupDao.Row, String> fileColumn;
    @FXML private TableColumn<BackupDao.Row, String> sizeColumn;
    @FXML private TableColumn<BackupDao.Row, String> statusColumn;
    @FXML private TableColumn<BackupDao.Row, String> noteColumn;

    private final BackupService service = new BackupService();
    private SessionUser owner;
    private volatile boolean running;

    @FXML private void initialize() {
        owner = Authorization.require(Role.ADMIN);
        column(startedColumn, row -> DateTimes.formatDateTime(row.startedAt()));
        column(userColumn, BackupDao.Row::user);
        column(fileColumn, row -> row.fileName() == null ? "—" : row.fileName());
        column(sizeColumn, row -> row.sizeBytes() == null ? "—" : size(row.sizeBytes()));
        column(statusColumn, row -> status(row.status()));
        column(noteColumn, row -> row.note() == null ? "" : row.note());
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        refresh();
    }

    private static void column(TableColumn<BackupDao.Row, String> column, Function<BackupDao.Row, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
    }

    static String status(StatusBackupa status) {
        return switch (status) {
            case U_TOKU -> "U toku";
            case USPJESNO -> "Uspješno";
            case NEUSPJESNO -> "Neuspješno";
        };
    }

    static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }

    @FXML private void onRefresh() { refresh(); }

    private void refresh() {
        AccountTask.run(screen, statusMessage, () -> service.history(owner), rows -> table.getItems().setAll(rows));
    }

    @FXML private void onBackup() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Spremi backup");
        chooser.setInitialFileName("backup-estipendija-"
                + DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").format(LocalDateTime.now()) + ".sql.gz");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SQL arhiva (*.sql.gz)", "*.sql.gz"));
        var file = chooser.showSaveDialog(screen.getScene().getWindow());
        if (file == null) return;
        if (running) return;
        running = true;
        backupButton.setDisable(true);
        AccountTask.run(screen, statusMessage, () -> {
            try {
                return service.run(owner, file.toPath());
            } finally {
                running = false;
                javafx.application.Platform.runLater(() -> backupButton.setDisable(false));
            }
        }, bytes -> {
            AccountTask.success(statusMessage, "Backup je napravljen (" + size(bytes) + ").");
            refresh();
        });
    }
}
