
package org.example.controller;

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

    @FXML private TableView<ApplicationDocument> documentsTable;
    @FXML private TableColumn<ApplicationDocument, Long> documentIdColumn;
    @FXML private TableColumn<ApplicationDocument, String> documentStatusColumn;
    @FXML private TableColumn<ApplicationDocument, String> documentNoteColumn;

    private final ApplicationDetailsService service =
            new ApplicationDetailsService();

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm");

    private Long applicationId;
    private String protocolNumber;
    private Runnable onBack;

    @FXML
    private void initialize() {
        SessionUser actor = Session.getCurrentUser();

        if (actor == null || actor.role() != Role.ADMIN) {
            throw new SecurityException(
                    "Nemate pravo pristupa detaljima prijave."
            );
        }

        configureTables();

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

        documentIdColumn.setCellValueFactory(data ->
                new ReadOnlyObjectWrapper<>(
                        data.getValue().getId()
                )
        );

        documentStatusColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        value(data.getValue().getStatus())
                )
        );

        documentNoteColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        value(data.getValue().getNapomenaKomisije())
                )
        );

        householdTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        documentsTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );
    }

    private void loadDetails() {
        if (applicationId == null) {
            return;
        }

        SessionUser actor = Session.getCurrentUser();
        long selectedId = applicationId;

        AccountTask.run(
                screen,
                statusMessage,
                () -> service.getDetails(actor, selectedId),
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
                : date.format(DATE_FORMAT);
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
