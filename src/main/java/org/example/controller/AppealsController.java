package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import org.example.dao.AppealDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusZalbe;
import org.example.service.AppealService;
import org.example.service.Authorization;
import org.example.util.DateTimes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Evidencija žalbi i odluka komisije. Odlučuje samo imenovani član komisije; administrator pregleda. */
public final class AppealsController {
    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Label count;
    @FXML private ComboBox<Choice<Long>> competitionFilter;
    @FXML private ComboBox<Choice<StatusZalbe>> statusFilter;
    @FXML private TableView<AppealDao.ReviewRow> table;
    @FXML private TableColumn<AppealDao.ReviewRow, String> protocolColumn;
    @FXML private TableColumn<AppealDao.ReviewRow, String> studentColumn;
    @FXML private TableColumn<AppealDao.ReviewRow, String> listColumn;
    @FXML private TableColumn<AppealDao.ReviewRow, String> submittedColumn;
    @FXML private TableColumn<AppealDao.ReviewRow, String> statusColumn;
    @FXML private TableColumn<AppealDao.ReviewRow, String> resolverColumn;
    @FXML private TextArea detail;
    @FXML private Button startButton;
    @FXML private Button acceptButton;
    @FXML private Button rejectButton;

    private record Choice<T>(T value, String label) {
        @Override public String toString() { return label; }
    }

    private final AppealService service = new AppealService();
    private SessionUser owner;
    private List<AppealDao.ReviewRow> all = List.of();
    private boolean updating;

    @FXML private void initialize() {
        owner = Authorization.require(Role.ADMIN, Role.KOMISIJA);
        boolean canDecide = owner.role() == Role.KOMISIJA;
        for (Button button : List.of(startButton, acceptButton, rejectButton)) {
            button.setVisible(canDecide);
            button.setManaged(canDecide);
        }
        column(protocolColumn, row -> row.protocol() == null ? "—" : row.protocol());
        column(studentColumn, AppealDao.ReviewRow::student);
        column(listColumn, row -> row.competition() + " · " + row.category() + " · verzija " + row.version());
        column(submittedColumn, row -> DateTimes.formatDateTime(row.submittedAt()));
        column(statusColumn, row -> AppealLabels.status(row.status()));
        column(resolverColumn, row -> row.resolver() == null ? "—" : row.resolver());
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, row) -> showSelected(row));
        statusFilter.getItems().add(new Choice<>(null, "Svi statusi"));
        for (var status : StatusZalbe.values()) {
            statusFilter.getItems().add(new Choice<>(status, AppealLabels.status(status)));
        }
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.setOnAction(event -> applyFilters());
        competitionFilter.getItems().add(new Choice<>(null, "Svi konkursi"));
        competitionFilter.getSelectionModel().selectFirst();
        competitionFilter.setOnAction(event -> applyFilters());
        detail.setEditable(false);
        detail.setWrapText(true);
        showSelected(null);
        refresh();
    }

    private static void column(TableColumn<AppealDao.ReviewRow, String> column,
                               Function<AppealDao.ReviewRow, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
    }

    @FXML private void onRefresh() { refresh(); }

    private void refresh() {
        AccountTask.run(screen, statusMessage, () -> service.review(owner), rows -> {
            all = rows;
            var competitions = new LinkedHashMap<Long, String>();
            for (var row : rows) competitions.putIfAbsent(row.competitionId(), row.competition());
            Long selected = competitionFilter.getValue() == null ? null : competitionFilter.getValue().value();
            updating = true;
            try {
                var choices = FXCollections.<Choice<Long>>observableArrayList(new Choice<>(null, "Svi konkursi"));
                competitions.forEach((id, name) -> choices.add(new Choice<>(id, name)));
                competitionFilter.setItems(choices);
                competitionFilter.setValue(choices.stream()
                        .filter(choice -> Objects.equals(choice.value(), selected)).findFirst()
                        .orElse(choices.getFirst()));
            } finally {
                updating = false;
            }
            applyFilters();
        });
    }

    private void applyFilters() {
        if (updating) return;
        Long competition = competitionFilter.getValue() == null ? null : competitionFilter.getValue().value();
        StatusZalbe status = statusFilter.getValue() == null ? null : statusFilter.getValue().value();
        Long keep = table.getSelectionModel().getSelectedItem() == null ? null
                : table.getSelectionModel().getSelectedItem().appealId();
        var rows = all.stream()
                .filter(row -> competition == null || row.competitionId() == competition)
                .filter(row -> status == null || row.status() == status)
                .toList();
        table.getItems().setAll(rows);
        count.setText(rows.size() + " od " + all.size());
        if (keep != null) {
            rows.stream().filter(row -> row.appealId() == keep).findFirst()
                    .ifPresent(row -> table.getSelectionModel().select(row));
        }
        if (table.getSelectionModel().getSelectedItem() == null) showSelected(null);
    }

    private void showSelected(AppealDao.ReviewRow row) {
        startButton.setDisable(row == null || row.status() != StatusZalbe.PODNESENA);
        boolean open = row != null && (row.status() == StatusZalbe.PODNESENA || row.status() == StatusZalbe.U_OBRADI);
        acceptButton.setDisable(!open);
        rejectButton.setDisable(!open);
        if (row == null) {
            detail.setText("Odaberite žalbu u tabeli.");
            return;
        }
        var text = new StringBuilder();
        text.append("Student: ").append(row.student())
                .append("\nProtokol: ").append(row.protocol() == null ? "—" : row.protocol())
                .append("\nLista: ").append(row.competition()).append(" / ").append(row.category())
                .append(", verzija ").append(row.version());
        if (row.position() != null) {
            text.append("\nPozicija na listi: ").append(row.position()).append(" (")
                    .append(row.total().toPlainString()).append(" bodova)");
        }
        text.append("\nPodnesena: ").append(DateTimes.formatDateTime(row.submittedAt()))
                .append("\n\nTekst žalbe:\n").append(row.text());
        if (row.decision() != null) {
            text.append("\n\nOdluka: ").append(AppealLabels.status(row.status()))
                    .append(" (").append(row.resolver()).append(", ")
                    .append(DateTimes.formatDateTime(row.resolvedAt())).append(")\nObrazloženje:\n")
                    .append(row.decision());
        }
        detail.setText(text.toString());
    }

    @FXML private void onStart() {
        var row = table.getSelectionModel().getSelectedItem();
        if (row == null) return;
        AccountTask.run(screen, statusMessage, () -> {
            service.startReview(owner, row.appealId());
            return null;
        }, ignored -> refresh());
    }

    @FXML private void onAccept() { decide(StatusZalbe.USVOJENA, "Usvajanje žalbe"); }

    @FXML private void onReject() { decide(StatusZalbe.ODBIJENA, "Odbijanje žalbe"); }

    private void decide(StatusZalbe decision, String title) {
        var row = table.getSelectionModel().getSelectedItem();
        if (row == null) return;
        TextArea reason = new TextArea();
        reason.setWrapText(true);
        reason.setPrefRowCount(7);
        reason.setPromptText("Obrazloženje odluke je obavezno.");
        VBox form = new VBox(8, new Label(title + ": " + row.student() + " (" + row.category() + ")"), reason);
        FormDialog.show(screen.getScene().getWindow(), title, form, 0,
                () -> AppealService.normalizeText(reason.getText(), "Obrazloženje odluke je obavezno."),
                text -> service.resolve(owner, row.appealId(), decision, text),
                this::refresh);
    }
}
