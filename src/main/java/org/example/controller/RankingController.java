package org.example.controller;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.example.controller.KonkursForms.Choice;
import org.example.dao.RankingDao.ListInfo;
import org.example.dao.RankingDao.Row;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.service.Authorization;
import org.example.service.RankingService;
import org.example.util.DateTimes;
import org.example.util.ThemeManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

public class RankingController {
    private static final String ALL = "Svi";

    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Label entryCount;
    @FXML private Button generateButton;
    @FXML private Button viewButton;
    @FXML private Button confirmButton;
    @FXML private Button publishButton;
    @FXML private ComboBox<Choice<Konkurs>> competitionBox;
    @FXML private ComboBox<Choice<Kategorija>> categoryBox;
    @FXML private ComboBox<Choice<ListInfo>> versionBox;
    @FXML private ComboBox<String> resultFilter;
    @FXML private TextField searchField;
    @FXML private TableView<Row> table;
    @FXML private TableColumn<Row, String> positionColumn;
    @FXML private TableColumn<Row, String> nameColumn;
    @FXML private TableColumn<Row, String> totalColumn;
    @FXML private TableColumn<Row, String> averageColumn;
    @FXML private TableColumn<Row, String> incomeColumn;
    @FXML private TableColumn<Row, String> yearColumn;
    @FXML private TableColumn<Row, String> resultColumn;
    @FXML private TableColumn<Row, String> tieColumn;
    @FXML private TableColumn<Row, String> protocolColumn;

    private final RankingService service = new RankingService();
    private SessionUser actor;
    private List<Row> rows = List.of();
    private boolean updating;

    @FXML
    private void initialize() {
        actor = Authorization.require(Role.ADMIN, Role.KOMISIJA);
        positionColumn.setCellValueFactory(d -> text(Integer.toString(d.getValue().position())));
        nameColumn.setCellValueFactory(d -> text(d.getValue().lastName() + " " + d.getValue().firstName()));
        totalColumn.setCellValueFactory(d -> text(number(d.getValue().total())));
        averageColumn.setCellValueFactory(d -> text(number(d.getValue().average())));
        incomeColumn.setCellValueFactory(d -> text(number(d.getValue().incomePerMember())));
        yearColumn.setCellValueFactory(d -> text(d.getValue().studyYear() == null ? "" : d.getValue().studyYear().toString()));
        resultColumn.setCellValueFactory(d -> text(resultLabel(d.getValue().status())));
        tieColumn.setCellValueFactory(d -> text(tieLabel(d.getValue().tieBreaker())));
        protocolColumn.setCellValueFactory(d -> text(d.getValue().protocol() == null ? "" : d.getValue().protocol()));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        resultFilter.getItems().setAll(ALL, "Ostvario", "Ispod crte");
        resultFilter.setValue(ALL);
        resultFilter.setOnAction(event -> applyFilters());
        searchField.textProperty().addListener((observable, old, value) -> applyFilters());
        competitionBox.setOnAction(event -> { if (!updating) loadCategories(); });
        categoryBox.setOnAction(event -> { if (!updating) loadVersions(null, null); });
        versionBox.setOnAction(event -> { if (!updating) loadItems(); });
        if (actor.role() == Role.KOMISIJA) {
            generateButton.visibleProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                    () -> competitionBox.getValue() != null
                            && org.example.service.CommitteeWorkPolicy.canGenerateRanking(competitionBox.getValue().value().getStatus()),
                    competitionBox.valueProperty()));
            generateButton.managedProperty().bind(generateButton.visibleProperty());
        }
        generateButton.disableProperty().bind(categoryBox.valueProperty().isNull());
        viewButton.disableProperty().bind(versionBox.valueProperty().isNull());
        if (actor.role() == Role.ADMIN) {
            confirmButton.setVisible(true);
            confirmButton.setManaged(true);
            publishButton.setVisible(true);
            publishButton.setManaged(true);
            confirmButton.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                    () -> versionBox.getValue() == null || !"NACRT".equals(versionBox.getValue().value().status()),
                    versionBox.valueProperty()));
            publishButton.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                    () -> versionBox.getValue() == null || !"POTVRDJENA".equals(versionBox.getValue().value().status()),
                    versionBox.valueProperty()));
        }
        loadCompetitions();
    }

    private void loadCompetitions() {
        AccountTask.run(screen, statusMessage, () -> service.competitions(actor), list -> {
            updating = true;
            competitionBox.getItems().setAll(list.stream()
                    .map(k -> new Choice<>(k.getNaziv() + " · " + k.getAkademskaGodina(), k)).toList());
            updating = false;
            if (list.isEmpty()) {
                AccountTask.message(statusMessage, "Nema konkursa za prikaz.", false);
            } else if (list.size() == 1) {
                competitionBox.getSelectionModel().selectFirst();
            }
        });
    }

    private void loadCategories() {
        clearList();
        var competition = competitionBox.getValue();
        if (competition == null) {
            return;
        }
        long id = competition.value().getId();
        AccountTask.run(screen, statusMessage, () -> service.categories(actor, id), list -> {
            updating = true;
            categoryBox.setValue(null);
            categoryBox.getItems().setAll(list.stream().map(k -> new Choice<>(k.getNaziv(), k)).toList());
            versionBox.getItems().clear();
            updating = false;
            if (list.size() == 1) {
                categoryBox.getSelectionModel().selectFirst();
            }
        });
    }

    private void loadVersions(Long selectListId, String successMessage) {
        clearList();
        var category = categoryBox.getValue();
        if (category == null) {
            return;
        }
        long id = category.value().getId();
        AccountTask.run(screen, statusMessage, () -> service.versions(actor, id), list -> {
            updating = true;
            versionBox.setValue(null);
            versionBox.getItems().setAll(list.stream().map(v -> new Choice<>("v" + v.version() + " · "
                    + (v.type().equals("KONACNA") ? "konačna" : "preliminarna") + " · " + statusLabel(v.status())
                    + " · " + DateTimes.formatDateTime(v.createdAt()), v)).toList());
            updating = false;
            if (list.isEmpty()) {
                AccountTask.message(statusMessage, "Za ovu kategoriju još nema rang-liste.", false);
                return;
            }
            var chosen = versionBox.getItems().stream()
                    .filter(c -> selectListId == null || c.value().id() == selectListId).findFirst()
                    .orElse(versionBox.getItems().getFirst());
            versionBox.setValue(chosen);
            if (successMessage != null) {
                AccountTask.success(statusMessage, successMessage);
            }
        });
    }

    private void loadItems() {
        var version = versionBox.getValue();
        if (version == null) {
            return;
        }
        long id = version.value().id();
        AccountTask.run(screen, statusMessage, () -> service.items(actor, id), list -> {
            rows = list;
            applyFilters();
        });
    }

    private void applyFilters() {
        String result = resultFilter.getValue();
        String search = searchField.getText() == null ? "" : searchField.getText().strip().toLowerCase(Locale.ROOT);
        var filtered = rows.stream()
                .filter(r -> result == null || ALL.equals(result)
                        || resultLabel(r.status()).equals(result))
                .filter(r -> search.isEmpty()
                        || (r.firstName() + " " + r.lastName()).toLowerCase(Locale.ROOT).contains(search)
                        || (r.lastName() + " " + r.firstName()).toLowerCase(Locale.ROOT).contains(search)
                        || r.protocol() != null && r.protocol().toLowerCase(Locale.ROOT).contains(search))
                .toList();
        table.setItems(FXCollections.observableArrayList(filtered));
        entryCount.setText(filtered.size() == 1 ? "1 stavka" : filtered.size() + " stavki");
    }

    @FXML
    private void onView() {
        var version = versionBox.getValue();
        var category = categoryBox.getValue();
        var competition = competitionBox.getValue();
        if (version == null || category == null || competition == null) {
            return;
        }
        ListInfo list = version.value();
        List<String> info = List.of(
                "Konkurs: " + competition.value().getNaziv() + " (" + competition.value().getAkademskaGodina() + ")",
                "Kategorija: " + category.value().getNaziv(),
                "Verzija " + list.version() + " · " + (list.type().equals("KONACNA") ? "konačna" : "preliminarna")
                        + " · " + statusLabel(list.status()) + " · kreirana " + DateTimes.formatDateTime(list.createdAt()));
        String title = (list.type().equals("KONACNA") ? "KONAČNA" : "PRELIMINARNA")
                + " LISTA STIPENDISTA ZA AKADEMSKU " + competition.value().getAkademskaGodina() + ". g.";
        long id = list.id();
        AccountTask.run(screen, statusMessage, () -> service.items(actor, id), items ->
                RankingWindow.show(screen.getScene().getWindow(), title, info, items,
                        "rang-lista-v" + list.version() + ".pdf"));
    }

    @FXML
    private void onClearFilters() {
        resultFilter.setValue(ALL);
        searchField.clear();
    }

    @FXML
    private void onGenerate() {
        var category = categoryBox.getValue();
        if (category == null || !generateButton.isVisible()) {
            return;
        }
        ButtonType preliminary = new ButtonType("Preliminarna", ButtonBar.ButtonData.OK_DONE);
        ButtonType finalList = new ButtonType("Konačna", ButtonBar.ButtonData.OTHER);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Nova verzija se sprema kao nacrt. Postojeće verzije ostaju nepromijenjene.",
                preliminary, finalList, new ButtonType("Odustani", ButtonBar.ButtonData.CANCEL_CLOSE));
        alert.initOwner(screen.getScene().getWindow());
        alert.setHeaderText("Generisati rang-listu za kategoriju \"" + category.value().getNaziv() + "\"?");
        alert.setTitle("Nova rang-lista");
        ThemeManager.apply(alert.getDialogPane());
        var choice = alert.showAndWait().orElse(null);
        if (choice != preliminary && choice != finalList) {
            return;
        }
        RankingService.ListType type = choice == finalList
                ? RankingService.ListType.KONACNA : RankingService.ListType.PRELIMINARNA;
        long id = category.value().getId();
        AccountTask.run(screen, statusMessage, () -> service.generate(actor, id, type), generated -> {
            loadVersions(generated.listId(), "Generisana rang-lista, verzija " + generated.version() + ".");
        });
    }

    @FXML
    private void onConfirm() {
        changeStatus("Potvrditi listu?", "Potvrđena lista se više ne može mijenjati. Nakon toga je može objaviti administrator.",
                "Potvrdi", true, "Lista je potvrđena.");
    }

    @FXML
    private void onPublish() {
        changeStatus("Objaviti listu?", "Objavljena lista je trajni snapshot i postaje vidljiva (žalbe, ugovori). Ovo se ne može vratiti.",
                "Objavi", false, "Lista je objavljena.");
    }

    private void changeStatus(String header, String text, String button, boolean confirmStep, String done) {
        var version = versionBox.getValue();
        if (version == null) {
            return;
        }
        ButtonType ok = new ButtonType(button, ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ok,
                new ButtonType("Odustani", ButtonBar.ButtonData.CANCEL_CLOSE));
        alert.initOwner(screen.getScene().getWindow());
        alert.setHeaderText(header);
        alert.setTitle("Rang-lista");
        ThemeManager.apply(alert.getDialogPane());
        if (alert.showAndWait().orElse(null) != ok) {
            return;
        }
        long id = version.value().id();
        AccountTask.run(screen, statusMessage, () -> {
            if (confirmStep) {
                service.confirm(actor, id);
            } else {
                service.publish(actor, id);
            }
            return null;
        }, ignored -> loadVersions(id, done));
    }

    private void clearList() {
        rows = List.of();
        updating = true;
        versionBox.setValue(null);
        versionBox.getItems().clear();
        updating = false;
        table.getItems().clear();
        entryCount.setText("0 stavki");
    }

    private static SimpleStringProperty text(String value) {
        return new SimpleStringProperty(value);
    }

    private static String number(BigDecimal value) {
        return value == null ? "—" : value.toPlainString().replace('.', ',');
    }

    private static String resultLabel(String status) {
        return switch (status) {
            case "OSTVARIO" -> "Ostvario";
            case "ISPOD_CRTE" -> "Ispod crte";
            default -> "Odbijen";
        };
    }

    private static String statusLabel(String status) {
        return switch (status) {
            case "NACRT" -> "nacrt";
            case "POTVRDJENA" -> "potvrđena";
            default -> "objavljena";
        };
    }

    private static String tieLabel(String rule) {
        if (rule == null) {
            return "";
        }
        return switch (rule) {
            case "VISI_PROSJEK" -> "Viši prosjek";
            case "NIZI_PRIHOD_PO_CLANU" -> "Niži prihod po članu";
            case "VISA_GODINA_STUDIJA" -> "Viša godina studija";
            case "RANIJE_VRIJEME_PRIJAVE" -> "Ranija prijava";
            default -> rule;
        };
    }
}
