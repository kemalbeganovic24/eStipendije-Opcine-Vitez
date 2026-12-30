package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.example.dao.AuditLogDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.service.AuditLogService;
import org.example.service.Authorization;
import org.example.util.DateTimes;

import java.util.function.Function;

/** Pregled revizijskog traga (samo administrator). */
public final class AuditLogController {
    private static final String[] ACTIONS = {"INSERT", "UPDATE", "DELETE", "STATUS_CHANGE", "SCORE_OVERRIDE",
            "DOCUMENT_DOWNLOAD", "DOCUMENT_REVIEW", "LOGIN", "LOGIN_FAILED", "LOGOUT", "RANK_PUBLISH", "BACKUP",
            "OTHER"};

    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Label count;
    @FXML private ComboBox<String> actionFilter;
    @FXML private TextField entityFilter;
    @FXML private TextField userFilter;
    @FXML private DatePicker fromDate;
    @FXML private DatePicker toDate;
    @FXML private TableView<AuditLogDao.Row> table;
    @FXML private TableColumn<AuditLogDao.Row, String> timeColumn;
    @FXML private TableColumn<AuditLogDao.Row, String> userColumn;
    @FXML private TableColumn<AuditLogDao.Row, String> actionColumn;
    @FXML private TableColumn<AuditLogDao.Row, String> entityColumn;
    @FXML private TableColumn<AuditLogDao.Row, String> descriptionColumn;
    @FXML private TextArea detail;

    private final AuditLogService service = new AuditLogService();
    private SessionUser owner;

    @FXML private void initialize() {
        owner = Authorization.require(Role.ADMIN);
        actionFilter.getItems().add("Sve akcije");
        actionFilter.getItems().addAll(ACTIONS);
        actionFilter.getSelectionModel().selectFirst();
        column(timeColumn, row -> DateTimes.formatDateTime(row.time()));
        column(userColumn, row -> row.user() == null || row.user().isBlank() ? "Sistem" : row.user());
        column(actionColumn, AuditLogDao.Row::action);
        column(entityColumn, row -> row.entity() + (row.entityId() == null ? "" : " #" + row.entityId()));
        column(descriptionColumn, row -> row.description() == null ? "" : row.description());
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, row) -> showSelected(row));
        detail.setEditable(false);
        detail.setWrapText(true);
        showSelected(null);
        onSearch();
    }

    private static void column(TableColumn<AuditLogDao.Row, String> column,
                               Function<AuditLogDao.Row, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
    }

    @FXML private void onSearch() {
        String action = actionFilter.getSelectionModel().getSelectedIndex() <= 0 ? null : actionFilter.getValue();
        var filter = new AuditLogDao.Filter(action, entityFilter.getText(), userFilter.getText(),
                DateTimes.startOfDayUtc(fromDate.getValue()), DateTimes.endOfDayUtc(toDate.getValue()));
        AccountTask.run(screen, statusMessage, () -> service.find(owner, filter), rows -> {
            table.getItems().setAll(rows);
            count.setText(rows.size() >= AuditLogService.LIMIT
                    ? "Prikazano posljednjih " + AuditLogService.LIMIT : rows.size() + " zapisa");
            showSelected(null);
        });
    }

    @FXML private void onClear() {
        actionFilter.getSelectionModel().selectFirst();
        entityFilter.clear();
        userFilter.clear();
        fromDate.setValue(null);
        toDate.setValue(null);
        onSearch();
    }

    private void showSelected(AuditLogDao.Row row) {
        if (row == null) {
            detail.setText("Odaberite zapis u tabeli.");
            return;
        }
        var text = new StringBuilder();
        text.append("Vrijeme: ").append(DateTimes.formatDateTime(row.time()))
                .append("\nKorisnik: ").append(row.user() == null ? "Sistem" : row.user())
                .append("\nUloga: ").append(row.role() == null ? "—" : row.role())
                .append("\nAkcija: ").append(row.action())
                .append("\nEntitet: ").append(row.entity()).append(row.entityId() == null ? "" : " #" + row.entityId())
                .append("\nIP adresa: ").append(row.ip() == null ? "—" : row.ip());
        if (row.description() != null) text.append("\n\nOpis:\n").append(row.description());
        if (row.oldValue() != null) text.append("\n\nStara vrijednost:\n").append(row.oldValue());
        if (row.newValue() != null) text.append("\n\nNova vrijednost:\n").append(row.newValue());
        detail.setText(text.toString());
    }
}
