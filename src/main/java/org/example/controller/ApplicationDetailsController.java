
package org.example.controller;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;

import org.example.model.*;
import org.example.service.ApplicationDetailsService;
import org.example.service.DocumentPreviewService;
import org.example.service.ScoringService;
import org.example.service.DocumentPreview;
import org.example.service.PdfValidation;
import org.example.service.SupplementRequestService;
import org.example.util.DateTimes;
import org.example.util.ThemeManager;
import org.example.util.Session;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class ApplicationDetailsController {

    @FXML private VBox screen;

    @FXML private Label protocolLabel;
    @FXML private Label statusBadge;
    @FXML private Label statusMessage;

    @FXML private Label applicationIdLabel;
    @FXML private Label submissionDateLabel;
    @FXML private Label competitionNameLabel;
    @FXML private Label academicYearLabel;

    @FXML private Label candidateNameLabel;
    @FXML private Label studentIdLabel;
    @FXML private Label emailLabel;
    @FXML private Label residenceLabel;

    @FXML private Label universityLabel;
    @FXML private Label facultyLabel;
    @FXML private Label studyProgramLabel;
    @FXML private Label studyCycleLabel;
    @FXML private Label studyYearLabel;
    @FXML private Label averageGradeLabel;

    @FXML private Label householdCountLabel;
    @FXML private Label documentCountLabel;
    @FXML private Label applicationNoteLabel;

    @FXML private TableView<HouseholdMember> householdTable;
    @FXML private TableColumn<HouseholdMember, String> memberNameColumn;
    @FXML private TableColumn<HouseholdMember, String> relationColumn;
    @FXML private TableColumn<HouseholdMember, Integer> birthYearColumn;
    @FXML private TableColumn<HouseholdMember, String> memberStatusColumn;

    @FXML private TableView<DocumentPreviewEntry> documentsTable;
    @FXML private TableColumn<DocumentPreviewEntry, Long> documentIdColumn;
    @FXML private TableColumn<DocumentPreviewEntry, String> documentTypeColumn;
    @FXML private TableColumn<DocumentPreviewEntry, String> documentNameColumn;
    @FXML private TableColumn<DocumentPreviewEntry, String> documentSizeColumn;
    @FXML private TableColumn<DocumentPreviewEntry, Integer> documentVersionColumn;
    @FXML private TableColumn<DocumentPreviewEntry, String> documentDateColumn;
    @FXML private Button previewButton;
    @FXML private Label previewStatusMessage;
    @FXML private ProgressIndicator previewProgress;
    @FXML private TableColumn<DocumentPreviewEntry, String> documentStatusColumn;
    @FXML private TableColumn<DocumentPreviewEntry, String> documentNoteColumn;

    @FXML private Button requestSupplementButton;
    @FXML private Label supplementFeedback;
    private final SupplementRequestService supplementService = new SupplementRequestService();
    private boolean supplementAllowed;

    @FXML private Label scoreTotalLabel;
    @FXML private Label scoreStatusMessage;
    @FXML private Button calculateButton;
    @FXML private TableView<ScoringService.Line> scoreTable;
    @FXML private TableColumn<ScoringService.Line, String> scoreCriterionColumn;
    @FXML private TableColumn<ScoringService.Line, String> scoreMaxColumn;
    @FXML private TableColumn<ScoringService.Line, String> scoreAutoColumn;
    @FXML private TableColumn<ScoringService.Line, String> scoreFinalColumn;
    @FXML private TableColumn<ScoringService.Line, String> scoreManualColumn;
    private final ScoringService scoringService = new ScoringService();

    private final ApplicationDetailsService service =
            new ApplicationDetailsService();

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm");

    private final DocumentPreviewService previewService = new DocumentPreviewService();

    private record OpenedPreview(DocumentPreview preview, DocumentPreview.Raster firstPage) {}

    private Long applicationId;
    private String protocolNumber;
    private Runnable onBack;

    @FXML
    private void initialize() {
        SessionUser actor = Session.getCurrentUser();

        if (actor == null || (actor.role() != Role.ADMIN && actor.role() != Role.KOMISIJA)) {
            throw new SecurityException(
                    "Nemate pravo pristupa detaljima prijave."
            );
        }

        configureTables();
        requestSupplementButton.setVisible(actor.role() == Role.KOMISIJA);
        requestSupplementButton.setManaged(requestSupplementButton.isVisible());
        requestSupplementButton.setDisable(true);
        documentsTable.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) ->
                updateSupplementButton());

        previewProgress.visibleProperty().bind(
                previewStatusMessage.textProperty().isEqualTo("Molimo sačekajte…"));
        previewProgress.managedProperty().bind(previewProgress.visibleProperty());

        previewProgress.setProgress(-1);

        previewProgress.setStyle(
                "-fx-opacity: 1; -fx-progress-color: -c-primary;"
        );

        previewButton.textProperty().bind(
                javafx.beans.binding.Bindings
                        .when(previewProgress.visibleProperty())
                        .then("Učitavanje dokumenta...")
                        .otherwise("Pregledaj dokument")
        );

        statusMessage.setVisible(false);
        statusMessage.setManaged(false);
    }

    public void setApplicationId(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException(
                    "ID prijave mora biti pozitivan."
            );
        }

        applicationId = id;
        loadDetails();
    }

    public void setOnBack(Runnable callback) {
        onBack = callback;
    }

    private void configureTables() {

        memberNameColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        value(data.getValue().name())
                )
        );

        relationColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        value(data.getValue().relation())
                )
        );

        birthYearColumn.setCellValueFactory(data ->
                new ReadOnlyObjectWrapper<>(
                        data.getValue().birthYear()
                )
        );

        memberStatusColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        value(data.getValue().status())
                )
        );

        documentIdColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(
                org.example.dao.DocumentDao.previewRowId(data.getValue().id())));
        documentTypeColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(value(data.getValue().type())));
        documentNameColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(value(data.getValue().name())));
        documentSizeColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(PdfValidation.sizeLabel(data.getValue().sizeBytes())));
        documentVersionColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().version()));
        documentDateColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(formatDate(data.getValue().uploadedAt())));
        documentStatusColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(value(data.getValue().status())));
        documentNoteColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(value(data.getValue().note())));
        previewButton.disableProperty().bind(documentsTable.getSelectionModel().selectedItemProperty().isNull());
        scoreCriterionColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().criterion()));
        scoreMaxColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(points(data.getValue().max())));
        scoreAutoColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(points(data.getValue().automatic())));
        scoreFinalColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(points(data.getValue().finalPoints())));
        scoreManualColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().manual() ? "Ručna" : ""));
        scoreTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        documentsTable.setRowFactory(table -> {
            TableRow<DocumentPreviewEntry> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && event.getButton() == javafx.scene.input.MouseButton.PRIMARY
                        && !row.isEmpty() && !screen.isDisabled()) {
                    onPreviewDocument();
                }
            });
            return row;
        });

        householdTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        documentsTable.setColumnResizePolicy(
                TableView.UNCONSTRAINED_RESIZE_POLICY
        );
    }

    @FXML
    private void onPreviewDocument() {
        DocumentPreviewEntry entry = documentsTable.getSelectionModel().getSelectedItem();
        if (entry == null || applicationId == null || screen.getScene() == null) return;
        SessionUser actor = Session.getCurrentUser();
        long selectedApplication = applicationId;
        AccountTask.run(screen, previewStatusMessage, () -> {
            DocumentPreview preview = previewService.open(actor, selectedApplication, entry.id());
            return new OpenedPreview(preview, preview.render(0, 2.0));
        }, opened -> {
            if (screen.getScene() != null && Session.isCurrent(actor)) {
                DocumentPreviewWindow.show(screen.getScene().getWindow(), actor, entry,
                        opened.preview(), opened.firstPage(), previewService, selectedApplication);
            }
        });
    }

    private void updateSupplementButton() {
        var selected = documentsTable.getSelectionModel().getSelectedItem();
        requestSupplementButton.setDisable(!supplementAllowed || selected == null || selected.id() <= 0
                || selected.status() != StatusDokumenta.NA_CEKANJU);
    }

    @FXML
    private void onRequestSupplement() {
        var selected = documentsTable.getSelectionModel().getSelectedItem();
        if (applicationId == null || selected == null || requestSupplementButton.isDisabled()) return;
        SessionUser actor = Session.getCurrentUser();
        long id = applicationId;
        Dialog<String> dialog = new Dialog<>();
        dialog.initOwner(screen.getScene().getWindow());
        dialog.setTitle("Zahtjev za dopunu dokumentacije");
        dialog.setHeaderText(selected.type() + " · verzija " + selected.version());
        TextArea reason = new TextArea();
        reason.setPromptText("Opišite šta student treba ispraviti ili dostaviti.");
        reason.setWrapText(true);
        reason.setPrefRowCount(4);
        Label count = new Label();
        count.textProperty().bind(Bindings.createStringBinding(() ->
                reason.getText().strip().length() + " / " + SupplementRequestService.MAX_REASON_LENGTH,
                reason.textProperty()));
        dialog.getDialogPane().setContent(new VBox(8, new Label("Razlog dopune (obavezan)"), reason, count));
        ButtonType send = new ButtonType("Zatraži dopunu", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(send, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(send).disableProperty().bind(Bindings.createBooleanBinding(
                () -> reason.getText().isBlank() || reason.getText().strip().length() > SupplementRequestService.MAX_REASON_LENGTH,
                reason.textProperty()));
        dialog.setResultConverter(button -> button == send ? reason.getText().strip() : null);
        ThemeManager.apply(dialog.getDialogPane());
        dialog.showAndWait().ifPresent(note -> AccountTask.run(screen, supplementFeedback, () -> {
            supplementService.request(actor, id, selected.id(), note);
            return null;
        }, ignored -> {
            requestSupplementButton.setDisable(true);
            AccountTask.success(supplementFeedback, "Zahtjev je poslan studentu. Prijava čeka dopunu.");
            loadDetails();
        }));
    }

    @FXML
    private void onCalculateScores() {
        if (applicationId == null) return;
        SessionUser actor = Session.getCurrentUser();
        long selectedId = applicationId;
        AccountTask.run(screen, scoreStatusMessage, () -> {
            scoringService.calculate(actor, selectedId);
            return scoringService.lines(actor, selectedId);
        }, lines -> {
            showScores(lines);
            AccountTask.success(scoreStatusMessage, "Bodovi su izračunati.");
        });
    }

    private void loadScores() {
        if (applicationId == null) return;
        SessionUser actor = Session.getCurrentUser();
        long selectedId = applicationId;
        AccountTask.run(screen, scoreStatusMessage, () -> scoringService.lines(actor, selectedId), this::showScores);
    }

    private void showScores(java.util.List<ScoringService.Line> lines) {
        scoreTable.setItems(FXCollections.observableArrayList(lines));
        scoreTotalLabel.setText(lines.isEmpty() ? "Nije izračunato"
                : "Ukupno: " + points(ScoringService.totalOf(lines)) + " bodova");
    }

    private static String points(java.math.BigDecimal value) {
        return value == null ? "—" : value.toPlainString().replace('.', ',');
    }

    private void loadDetails() {
        if (applicationId == null) {
            return;
        }

        SessionUser actor = Session.getCurrentUser();
        long selectedId = applicationId;
        AccountTask.message(previewStatusMessage, "", false);

        AccountTask.run(
                screen,
                statusMessage,
                () -> actor.role() == Role.KOMISIJA
                        ? service.getAssignedDetails(actor, selectedId)
                        : service.getDetails(actor, selectedId),
                this::showDetails
        );
    }

    private void showDetails(
            ApplicationDetailsService.ApplicationDetails details
    ) {
        Application application = details.application();
        Student student = details.student();
        Konkurs competition = details.competition();
        AuthUser account = details.candidateAccount();
        SessionUser actor = Session.getCurrentUser();
        supplementAllowed = actor != null && actor.role() == Role.KOMISIJA
                && SupplementRequestService.canRequest(application.getStatus(), competition.getStatus(),
                competition.getRokDopune(), DateTimes.nowUtc());
        requestSupplementButton.setTooltip(new Tooltip(supplementAllowed
                ? "Odaberite posljednju verziju dokumenta na čekanju."
                : "Dopuna nije dostupna: provjerite status i rok dopune konkursa."));

        protocolNumber = application.getBrojProtokola();

        protocolLabel.setText(
                "Broj protokola: " + value(protocolNumber)
        );

        statusBadge.setText(value(application.getStatus()));

        applicationIdLabel.setText(value(application.getId()));

        submissionDateLabel.setText(
                formatDate(application.getVrijemeZaprimanja())
        );

        competitionNameLabel.setText(
                value(competition.getNaziv())
        );

        academicYearLabel.setText(
                value(competition.getAkademskaGodina())
        );

        candidateNameLabel.setText(
                value(account.fullName())
        );

        studentIdLabel.setText(
                value(student.getId())
        );

        emailLabel.setText(
                value(account.user().getEmail())
        );

        residenceLabel.setText(
                value(student.getMjesto())
        );

        universityLabel.setText(
                firstAvailable(
                        application.getUniverzitetSnapshot(),
                        student.getNazivUniverziteta()
                )
        );

        facultyLabel.setText(
                firstAvailable(
                        application.getFakultetSnapshot(),
                        student.getNazivFakulteta()
                )
        );

        studyProgramLabel.setText(
                firstAvailable(
                        application.getSmjerSnapshot(),
                        student.getSmjer()
                )
        );

        studyCycleLabel.setText(
                value(application.getCiklusStudijaSnapshot())
        );

        studyYearLabel.setText(
                value(application.getGodinaStudijaSnapshot())
        );

        averageGradeLabel.setText(
                application.getProsjekOcjenaSnapshot() == null
                        ? "Nije navedeno"
                        : application.getProsjekOcjenaSnapshot()
                        .toPlainString()
        );

        householdTable.setItems(
                FXCollections.observableArrayList(details.household())
        );

        documentsTable.setItems(
                FXCollections.observableArrayList(details.documents())
        );

        updateSupplementButton();

        int householdCount = details.household().size();
        int documentCount = details.documents().size();

        householdCountLabel.setText(
                householdCount + " članova"
        );

        documentCountLabel.setText(
                documentCount + " dokumenata"
        );

        applicationNoteLabel.setText(
                value(application.getNapomena())
        );
        loadScores();
    }

    private static String value(Object value) {
        if (value == null || value.toString().isBlank()) {
            return "Nije navedeno";
        }

        return value.toString();
    }

    private static String firstAvailable(
            String primary,
            String fallback
    ) {
        if (primary != null && !primary.isBlank()) {
            return primary;
        }

        return value(fallback);
    }

    private static String formatDate(LocalDateTime date) {
        return date == null
                ? "Nije navedeno"
                : org.example.util.DateTimes.formatDateTime(date);
    }


    @FXML
    private void onRefresh() {
        if (applicationId == null) {
            return;
        }

        loadDetails();
    }

    @FXML
    private void onBack() {
        if (onBack != null) {
            onBack.run();
        }
    }

    @FXML
    private void onCopyProtocol() {
        if (protocolNumber == null || protocolNumber.isBlank()) {
            AccountTask.message(
                    statusMessage,
                    "Broj protokola nije dostupan.",
                    true
            );
            return;
        }

        ClipboardContent content = new ClipboardContent();
        content.putString(protocolNumber);

        boolean copied = Clipboard.getSystemClipboard()
                .setContent(content);

        if (copied) {
            AccountTask.success(
                    statusMessage,
                    "Broj protokola uspješno kopiran."
            );
        } else {
            AccountTask.message(
                    statusMessage,
                    "Kopiranje nije uspjelo.",
                    true
            );
        }
    }

}
