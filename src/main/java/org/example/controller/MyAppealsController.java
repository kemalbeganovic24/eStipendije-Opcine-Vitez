package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import org.example.dao.AppealDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.service.AppealService;
import org.example.service.Authorization;
import org.example.util.DateTimes;

import java.util.function.Function;

/** Student vidi svoje pozicije na objavljenim preliminarnim listama i podnosi žalbu u roku. */
public final class MyAppealsController {
    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Label detailLabel;
    @FXML private TableView<AppealDao.StudentRow> table;
    @FXML private TableColumn<AppealDao.StudentRow, String> competitionColumn;
    @FXML private TableColumn<AppealDao.StudentRow, String> categoryColumn;
    @FXML private TableColumn<AppealDao.StudentRow, String> listColumn;
    @FXML private TableColumn<AppealDao.StudentRow, String> positionColumn;
    @FXML private TableColumn<AppealDao.StudentRow, String> totalColumn;
    @FXML private TableColumn<AppealDao.StudentRow, String> itemColumn;
    @FXML private TableColumn<AppealDao.StudentRow, String> deadlineColumn;
    @FXML private TableColumn<AppealDao.StudentRow, String> appealColumn;
    @FXML private Button appealButton;

    private final AppealService service = new AppealService();
    private SessionUser owner;

    @FXML private void initialize() {
        owner = Authorization.require(Role.STUDENT);
        column(competitionColumn, AppealDao.StudentRow::competition);
        column(categoryColumn, AppealDao.StudentRow::category);
        column(listColumn, row -> "Verzija " + row.version());
        column(positionColumn, row -> Integer.toString(row.position()));
        column(totalColumn, row -> row.total().toPlainString());
        column(itemColumn, row -> AppealLabels.item(row.itemStatus()));
        column(deadlineColumn, row -> DateTimes.formatDateTime(row.deadline()));
        column(appealColumn, row -> AppealLabels.status(row.appealStatus()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, row) -> showSelected(row));
        showSelected(null);
        refresh();
    }

    private static void column(TableColumn<AppealDao.StudentRow, String> column,
                               Function<AppealDao.StudentRow, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
    }

    private void showSelected(AppealDao.StudentRow row) {
        appealButton.setDisable(row == null || !AppealService.canAppeal(row));
        if (row == null) {
            detailLabel.setText("Odaberite listu u tabeli.");
        } else if (row.appealId() == null) {
            detailLabel.setText(AppealService.canAppeal(row)
                    ? "Možete podnijeti žalbu do " + DateTimes.formatDateTime(row.deadline()) + "."
                    : "Rok za žalbu je istekao (" + DateTimes.formatDateTime(row.deadline()) + ").");
        } else {
            String text = "Žalba podnesena " + DateTimes.formatDateTime(row.submittedAt())
                    + ". Status: " + AppealLabels.status(row.appealStatus()) + ".";
            if (row.decision() != null) {
                text += "\nOdluka komisije (" + DateTimes.formatDateTime(row.resolvedAt()) + "): " + row.decision();
            }
            detailLabel.setText(text);
        }
    }

    @FXML private void onRefresh() { refresh(); }

    private void refresh() {
        var selected = table.getSelectionModel().getSelectedItem();
        Long keepApplication = selected == null ? null : selected.applicationId();
        Long keepList = selected == null ? null : selected.rankListId();
        AccountTask.run(screen, statusMessage, () -> service.myAppeals(owner), rows -> {
            table.getItems().setAll(rows);
            if (keepApplication != null) {
                rows.stream().filter(r -> r.applicationId() == keepApplication && r.rankListId() == keepList)
                        .findFirst().ifPresent(r -> table.getSelectionModel().select(r));
            }
            if (rows.isEmpty()) {
                detailLabel.setText("Nema objavljenih preliminarnih lista na kojima se nalazi vaša prijava.");
            } else if (table.getSelectionModel().getSelectedItem() == null) {
                showSelected(null);
            }
        });
    }

    @FXML private void onAppeal() {
        var row = table.getSelectionModel().getSelectedItem();
        if (row == null || !AppealService.canAppeal(row)) return;
        TextArea text = new TextArea();
        text.setWrapText(true);
        text.setPrefRowCount(8);
        text.setPromptText("Obrazložite žalbu (najviše " + AppealService.MAX_TEXT_LENGTH + " znakova).");
        VBox form = new VBox(8,
                new Label("Žalba na preliminarnu listu: " + row.competition() + " / " + row.category()
                        + " (verzija " + row.version() + ")"),
                text);
        FormDialog.show(screen.getScene().getWindow(), "Podnošenje žalbe", form, 0,
                () -> AppealService.normalizeText(text.getText(), "Unesite tekst žalbe."),
                content -> service.submit(owner, row.applicationId(), row.rankListId(), content),
                this::refresh);
    }
}
