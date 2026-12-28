package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import org.example.model.AssignedApplicationRow;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusDodjele;
import org.example.model.StatusPrijave;
import org.example.service.AssignedApplications;
import org.example.service.AssignedApplicationsService;
import org.example.service.Authorization;
import org.example.util.DateTimes;
import org.example.util.Session;

import java.util.List;
import java.util.function.Function;
import java.util.function.LongConsumer;

public final class AssignedApplicationsController {
    @FXML private VBox screen;
    @FXML private Label count;
    @FXML private Label total;
    @FXML private Label statusMessage;
    @FXML private Label emptyMessage;
    @FXML private ComboBox<Choice<Long>> competitionFilter;
    @FXML private ComboBox<Choice<StatusPrijave>> statusFilter;
    @FXML private ComboBox<Choice<StatusDodjele>> assignmentFilter;
    @FXML private TextField searchField;
    @FXML private TableView<AssignedApplicationRow> table;
    @FXML private TableColumn<AssignedApplicationRow, String> protocolColumn;
    @FXML private TableColumn<AssignedApplicationRow, String> competitionColumn;
    @FXML private TableColumn<AssignedApplicationRow, String> statusColumn;
    @FXML private TableColumn<AssignedApplicationRow, String> assignmentColumn;
    @FXML private TableColumn<AssignedApplicationRow, String> submittedColumn;
    @FXML private TableColumn<AssignedApplicationRow, String> assignedColumn;
    @FXML private Button detailsButton;

    private final AssignedApplicationsService service = new AssignedApplicationsService();
    private SessionUser owner;
    private LongConsumer openDetails;
    private boolean updating;

    private record Choice<T>(T value, String label) {
        @Override public String toString() { return label; }
    }

    @FXML private void initialize() {
        owner = Authorization.require(Role.KOMISIJA);
        configureTable();
        updating = true;
        competitionFilter.getItems().add(new Choice<>(null, "Svi konkursi"));
        statusFilter.getItems().add(new Choice<>(null, "Svi statusi"));
        for (var status : StatusPrijave.values()) {
            statusFilter.getItems().add(new Choice<>(status, AssignedApplicationLabels.application(status)));
        }
        assignmentFilter.getItems().add(new Choice<>(null, "Sve dodjele"));
        for (var status : List.of(StatusDodjele.DODIJELJENA, StatusDodjele.U_OBRADI, StatusDodjele.ZAVRSENA)) {
            assignmentFilter.getItems().add(new Choice<>(status, AssignedApplicationLabels.assignment(status)));
        }
        competitionFilter.getSelectionModel().selectFirst();
        statusFilter.getSelectionModel().selectFirst();
        assignmentFilter.getSelectionModel().selectFirst();
        updating = false;
        competitionFilter.setOnAction(event -> filterChanged());
        statusFilter.setOnAction(event -> filterChanged());
        assignmentFilter.setOnAction(event -> filterChanged());
    }

    private void configureTable() {
        column(protocolColumn, row -> (row.protocol() == null ? "—" : row.protocol())
                + " · ID " + row.studentId());
        column(competitionColumn, AssignedApplicationRow::competitionLabel);
        column(statusColumn, row -> AssignedApplicationLabels.application(row.applicationStatus()));
        column(assignmentColumn, row -> AssignedApplicationLabels.assignment(row.assignmentStatus()));
        column(submittedColumn, row -> DateTimes.formatDateTime(row.submittedAt()));
        column(assignedColumn, row -> DateTimes.formatDateTime(row.assignedAt()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        detailsButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        table.setRowFactory(view -> {
            var row = new TableRow<AssignedApplicationRow>();
            row.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && !row.isEmpty()) {
                    open(row.getItem());
                }
            });
            return row;
        });
        table.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                onOpenDetails();
                event.consume();
            }
        });
    }

    private static void column(TableColumn<AssignedApplicationRow, String> column,
                               Function<AssignedApplicationRow, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
        column.setCellFactory(ignored -> new TableCell<>() {
            @Override protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                setText(empty ? null : text);
                setTooltip(empty || text == null || text.isBlank() ? null : new Tooltip(text));
            }
        });
    }

    public void setOnOpenDetails(LongConsumer callback) {
        openDetails = callback;
    }

    /** Called on navigation and on returning from details; never reuse stale table data. */
    public void refresh() {
        if (updating || screen.isDisable()) return;
        var selected = table.getSelectionModel().getSelectedItem();
        Long previousId = selected == null ? null : selected.applicationId();
        Long competitionId = value(competitionFilter);
        clearRows();
        if (!Session.isCurrent(owner)) {
            AccountTask.message(statusMessage, "Sesija više nije aktivna.", true);
            return;
        }
        // AccountTask disables the screen while the database request is running.
        AccountTask.run(screen, statusMessage, () -> service.load(owner),
                snapshot -> populate(snapshot, competitionId, previousId));
    }

    private void clearRows() {
        table.getSelectionModel().clearSelection();
        table.getItems().clear();
        count.setText("—");
        total.setText("—");
        emptyMessage.setText("Nema učitanih prijava. Osvježite prikaz.");
    }

    private void populate(AssignedApplications snapshot, Long competitionId, Long previousId) {
        updating = true;
        try {
            var choices = FXCollections.<Choice<Long>>observableArrayList(new Choice<>(null, "Svi konkursi"));
            for (var competition : snapshot.competitions()) {
                choices.add(new Choice<>(competition.id(), competition.label()));
            }
            competitionFilter.setItems(choices);
            competitionFilter.setValue(choices.stream()
                    .filter(choice -> java.util.Objects.equals(choice.value(), competitionId))
                    .findFirst().orElse(choices.getFirst()));
        } finally {
            updating = false;
        }
        var rows = snapshot.filter(value(competitionFilter), value(statusFilter), value(assignmentFilter),
                searchField.getText());
        table.setItems(FXCollections.observableArrayList(rows));
        table.sort();
        total.setText(Integer.toString(snapshot.rows().size()));
        count.setText(Integer.toString(rows.size()));
        emptyMessage.setText(snapshot.rows().isEmpty()
                ? "Trenutno nemate dodijeljenih prijava."
                : "Nema prijava koje odgovaraju filterima.");
        if (previousId != null) {
            rows.stream().filter(row -> row.applicationId() == previousId).findFirst()
                    .ifPresent(row -> table.getSelectionModel().select(row));
        }
    }

    private static <T> T value(ComboBox<Choice<T>> box) {
        return box.getValue() == null ? null : box.getValue().value();
    }

    private void filterChanged() {
        if (!updating) refresh();
    }

    @FXML private void onRefresh() { refresh(); }
    @FXML private void onSearch() { refresh(); }

    @FXML private void onClearFilters() {
        updating = true;
        try {
            competitionFilter.getSelectionModel().selectFirst();
            statusFilter.getSelectionModel().selectFirst();
            assignmentFilter.getSelectionModel().selectFirst();
            searchField.clear();
            table.getSelectionModel().clearSelection();
        } finally {
            updating = false;
        }
        refresh();
    }

    @FXML private void onOpenDetails() { open(table.getSelectionModel().getSelectedItem()); }

    private void open(AssignedApplicationRow row) {
        if (row != null && !screen.isDisable() && Session.isCurrent(owner) && openDetails != null
                && table.getItems().contains(row)) {
            // Existing details service rechecks the assignment and active membership in the database.
            openDetails.accept(row.applicationId());
        }
    }
}
