
package org.example.controller;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.VBox;

import org.example.model.Application;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;
import org.example.service.ApplicationListService;
import org.example.service.ApplicationImportService;
import org.example.service.KonkursService;
import org.example.util.Session;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

public class ApplicationsListController {

    @FXML private VBox screen;
    @FXML private Label applicationCount;
    @FXML private Label listTitle;
    @FXML private Label statusMessage;
    @FXML private Button importButton;

    @FXML private ComboBox<CompetitionChoice> competitionFilter;
    @FXML private ComboBox<StatusPrijave> statusFilter;
    @FXML private TextField searchField;

    @FXML private TableView<Application> applicationsTable;
    @FXML private javafx.scene.control.Button detailsButton;

    private LongConsumer onOpenDetails;
    private boolean updatingFilters;
    @FXML private TableColumn<Application, Long> idColumn;
    @FXML private TableColumn<Application, String> protocolColumn;
    @FXML private TableColumn<Application, String> competitionColumn;
    @FXML private TableColumn<Application, Long> studentColumn;
    @FXML private TableColumn<Application, String> statusColumn;
    @FXML private TableColumn<Application, String> dateColumn;

    private final ApplicationListService applicationService =
            new ApplicationListService();

    private final KonkursService konkursService =
            new KonkursService();

    private final Map<Long, String> competitionNames =
            new HashMap<>();

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm");

    private record CompetitionChoice(Long id, String name) {
        @Override
        public String toString() {
            return name;
        }
    }

    @FXML
    private void initialize() {

        SessionUser actor = Session.getCurrentUser();

        if (actor == null || (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA)) {
            throw new SecurityException(
                    "Nemate pravo pristupa listi prijava."
            );
        }

        if (actor.role() == Role.KOMISIJA) listTitle.setText("Dodijeljene prijave");
        importButton.setVisible(actor.role() == Role.ADMIN);
        importButton.setManaged(actor.role() == Role.ADMIN);
        configureTable();
        configureFilters();
        loadInitialData();
    }

    private void configureTable() {

        idColumn.setCellValueFactory(
                new PropertyValueFactory<>("id")
        );

        protocolColumn.setCellValueFactory(
                new PropertyValueFactory<>("brojProtokola")
        );

        studentColumn.setCellValueFactory(
                new PropertyValueFactory<>("studentId")
        );

        competitionColumn.setCellValueFactory(data -> {
            Application application = data.getValue();

            String name = competitionNames.getOrDefault(
                    application.getKonkursId(),
                    "Konkurs #" + application.getKonkursId()
            );

            return new javafx.beans.property.SimpleStringProperty(name);
        });

        statusColumn.setCellValueFactory(data -> {
            StatusPrijave status = data.getValue().getStatus();

            return new javafx.beans.property.SimpleStringProperty(
                    status == null ? "" : status.name()
            );
        });

        dateColumn.setCellValueFactory(data -> {
            Application application = data.getValue();

            String date = application.getVrijemeZaprimanja() == null
                    ? ""
                    : org.example.util.DateTimes.formatDateTime(application.getVrijemeZaprimanja());

            return new javafx.beans.property.SimpleStringProperty(date);
        });


        detailsButton.disableProperty().bind(
                applicationsTable.getSelectionModel()
                        .selectedItemProperty()
                        .isNull()
        );

        applicationsTable.setRowFactory(table -> {
            javafx.scene.control.TableRow<Application> row =
                    new javafx.scene.control.TableRow<>();

            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openSelectedApplication(row.getItem());
                }
            });

            return row;
        });


        applicationsTable.setColumnResizePolicy(
                TableView.UNCONSTRAINED_RESIZE_POLICY
        );
    }

    private void configureFilters() {

        statusFilter.setItems(
                FXCollections.observableArrayList(
                        StatusPrijave.values()
                )
        );

        competitionFilter.setPromptText("Svi konkursi");
        statusFilter.setPromptText("Svi statusi");

        competitionFilter.setOnAction(event -> { if (!updatingFilters) loadApplications(); });
        statusFilter.setOnAction(event -> { if (!updatingFilters) loadApplications(); });

        searchField.setOnAction(event -> loadApplications());
    }

    private void loadInitialData() {

        SessionUser actor = Session.getCurrentUser();
        AccountTask.run(
                screen,
                statusMessage,
                () -> actor.role() == Role.KOMISIJA
                        ? applicationService.listAssignedCompetitions(actor)
                        : konkursService.listCompetitions(),
                this::populateCompetitions
        );
    }

    private void populateCompetitions(List<Konkurs> competitions) {

        updatingFilters = true;
        competitionNames.clear();

        competitionFilter.getItems().clear();

        competitionFilter.getItems().add(
                new CompetitionChoice(null, "Svi konkursi")
        );

        for (Konkurs konkurs : competitions) {

            competitionNames.put(
                    konkurs.getId(),
                    konkurs.getNaziv()
            );

            competitionFilter.getItems().add(
                    new CompetitionChoice(
                            konkurs.getId(),
                            konkurs.getNaziv()
                    )
            );
        }

        competitionFilter.getSelectionModel().selectFirst();
        updatingFilters = false;

        loadApplications();
    }

    private void loadApplications() {
        loadApplications(null);
    }

    private void loadApplications(String notice) {

        SessionUser actor = Session.getCurrentUser();

        CompetitionChoice selected =
                competitionFilter.getValue();

        Long competitionId =
                selected == null ? null : selected.id();

        StatusPrijave status = statusFilter.getValue();

        String search = searchField.getText();

        AccountTask.run(
                screen,
                statusMessage,
                () -> actor.role() == Role.KOMISIJA
                        ? applicationService.findAssignedFiltered(actor, competitionId, status, search)
                        : applicationService.findFiltered(actor, competitionId, status, search),
                applications -> {
                    populateApplications(applications);
                    if (notice != null) AccountTask.success(statusMessage, notice);
                }
        );
    }

    @FXML
    private void onImport() {
        SessionUser actor = Session.getCurrentUser();
        if (actor == null || actor.role() != Role.ADMIN) throw new SecurityException("Uvoz je dostupan administratoru.");
        var service = new ApplicationImportService();
        var filter = competitionFilter.getValue();
        AccountTask.run(screen, statusMessage, () -> service.targets(actor), targets ->
                new ApplicationImportDialog(actor, service).show(screen.getScene().getWindow(), targets,
                        filter == null ? null : filter.id(), (target, result) -> {
                            updatingFilters = true;
                            competitionNames.put(target.competitionId(), target.competition());
                            competitionFilter.setValue(new CompetitionChoice(target.competitionId(), target.competition()));
                            statusFilter.setValue(StatusPrijave.DRAFT);
                            searchField.clear();
                            updatingFilters = false;
                            loadApplications("Uvezeno nacrta: " + result.imported() + ". Novih računa: "
                                    + result.newAccounts() + "." + (result.newAccounts() == 0 ? ""
                                    : " Za nove račune postavite lozinke u upravljanju korisnicima."));
                        }));
    }

    private void populateApplications(List<Application> applications) {

        applicationsTable.setItems(
                FXCollections.observableArrayList(applications)
        );

        applicationCount.setText(
                applications.size() == 1
                        ? "1 prijava"
                        : applications.size() + " prijava"
        );
    }

    @FXML
    private void onRefresh() {
        loadInitialData();
    }

    @FXML
    private void onSearch() {
        loadApplications();
    }

    @FXML
    private void onClearFilters() {

        updatingFilters = true;
        competitionFilter.getSelectionModel().selectFirst();
        statusFilter.getSelectionModel().clearSelection();
        searchField.clear();
        updatingFilters = false;

        loadApplications();
    }


    public void setOnOpenDetails(LongConsumer callback) {
        this.onOpenDetails = callback;
    }

    @FXML
    private void onOpenDetails() {
        openSelectedApplication(
                applicationsTable.getSelectionModel().getSelectedItem()
        );
    }

    private void openSelectedApplication(Application application) {
        if (application == null || onOpenDetails == null) {
            return;
        }

        onOpenDetails.accept(application.getId());
    }


}
