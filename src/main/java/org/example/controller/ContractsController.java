package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.example.dao.ContractTemplateDao;
import org.example.dao.ContractViewDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusUgovora;
import org.example.service.Authorization;
import org.example.service.ContractService;
import org.example.service.ContractTemplates;
import org.example.util.DateTimes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Function;

/** Ugovori o stipendiranju: dobitnici, ugovori i šabloni (samo administrator). */
public final class ContractsController {
    private static final java.time.format.DateTimeFormatter DATE =
            java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy.");

    @FXML private VBox screen;
    @FXML private Label statusMessage;

    @FXML private TableView<ContractViewDao.Row> contractTable;
    @FXML private TableColumn<ContractViewDao.Row, String> numberColumn;
    @FXML private TableColumn<ContractViewDao.Row, String> studentColumn;
    @FXML private TableColumn<ContractViewDao.Row, String> categoryColumn;
    @FXML private TableColumn<ContractViewDao.Row, String> monthlyColumn;
    @FXML private TableColumn<ContractViewDao.Row, String> installmentsColumn;
    @FXML private TableColumn<ContractViewDao.Row, String> totalColumn;
    @FXML private TableColumn<ContractViewDao.Row, String> dateColumn;
    @FXML private TableColumn<ContractViewDao.Row, String> contractStatusColumn;
    @FXML private Button pdfButton;
    @FXML private Button downloadButton;
    @FXML private Button signedButton;
    @FXML private Button activateButton;
    @FXML private Button completeButton;
    @FXML private Button terminateButton;

    @FXML private TableView<ContractViewDao.Candidate> candidateTable;
    @FXML private TableColumn<ContractViewDao.Candidate, String> candStudentColumn;
    @FXML private TableColumn<ContractViewDao.Candidate, String> candCompetitionColumn;
    @FXML private TableColumn<ContractViewDao.Candidate, String> candCategoryColumn;
    @FXML private TableColumn<ContractViewDao.Candidate, String> candPositionColumn;
    @FXML private TableColumn<ContractViewDao.Candidate, String> candAccountColumn;
    @FXML private Button createButton;

    @FXML private TableView<ContractTemplateDao.Template> templateTable;
    @FXML private TableColumn<ContractTemplateDao.Template, String> tplNameColumn;
    @FXML private TableColumn<ContractTemplateDao.Template, String> tplVersionColumn;
    @FXML private TableColumn<ContractTemplateDao.Template, String> tplActiveColumn;
    @FXML private TableColumn<ContractTemplateDao.Template, String> tplCreatedColumn;
    @FXML private TextArea templatePreview;
    @FXML private Button deactivateButton;

    private final ContractService service = new ContractService();
    private SessionUser owner;

    @FXML private void initialize() {
        owner = Authorization.require(Role.ADMIN);
        col(numberColumn, ContractViewDao.Row::number);
        col(studentColumn, ContractViewDao.Row::student);
        col(categoryColumn, row -> row.competition() + " / " + row.category());
        col(monthlyColumn, row -> ContractLabels.money(row.monthly()));
        col(installmentsColumn, row -> Integer.toString(row.installments()));
        col(totalColumn, row -> ContractLabels.money(row.total()));
        col(dateColumn, row -> row.contractDate() == null ? "" : row.contractDate().format(DATE));
        col(contractStatusColumn, row -> ContractLabels.status(row.status()) + (row.hasPdf() ? " · PDF" : ""));
        col(candStudentColumn, ContractViewDao.Candidate::student);
        col(candCompetitionColumn, ContractViewDao.Candidate::competition);
        col(candCategoryColumn, ContractViewDao.Candidate::category);
        col(candPositionColumn, row -> row.position() + ". (" + row.total().toPlainString() + " b.)");
        col(candAccountColumn, row -> row.account() == null || row.account().isBlank() ? "Nema računa" : "Ima račun");
        col(tplNameColumn, ContractTemplateDao.Template::name);
        col(tplVersionColumn, row -> Integer.toString(row.version()));
        col(tplActiveColumn, row -> row.active() ? "Aktivan" : "Neaktivan");
        col(tplCreatedColumn, row -> DateTimes.formatDateTime(row.createdAt()));
        for (TableView<?> table : java.util.List.of(contractTable, candidateTable, templateTable)) {
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        }
        contractTable.getSelectionModel().selectedItemProperty().addListener((o, a, row) -> updateContractButtons(row));
        candidateTable.getSelectionModel().selectedItemProperty()
                .addListener((o, a, row) -> createButton.setDisable(row == null));
        templateTable.getSelectionModel().selectedItemProperty().addListener((o, a, row) -> {
            templatePreview.setText(row == null ? "" : row.content());
            deactivateButton.setDisable(row == null || !row.active());
        });
        templatePreview.setEditable(false);
        templatePreview.setWrapText(true);
        updateContractButtons(null);
        createButton.setDisable(true);
        deactivateButton.setDisable(true);
        refresh();
    }

    private static <T> void col(TableColumn<T, String> column, Function<T, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
    }

    private void updateContractButtons(ContractViewDao.Row row) {
        StatusUgovora status = row == null ? null : row.status();
        boolean beforeSigning = status == StatusUgovora.NACRT || status == StatusUgovora.PRIPREMLJEN;
        pdfButton.setDisable(!beforeSigning);
        downloadButton.setDisable(row == null || !row.hasPdf());
        signedButton.setDisable(status != StatusUgovora.PRIPREMLJEN);
        activateButton.setDisable(status != StatusUgovora.POTPISAN);
        completeButton.setDisable(status != StatusUgovora.AKTIVAN);
        terminateButton.setDisable(row == null || status == StatusUgovora.ZAVRSEN || status == StatusUgovora.RASKINUT);
    }

    @FXML private void onRefresh() { refresh(); }

    private void refresh() {
        Long keepContract = contractTable.getSelectionModel().getSelectedItem() == null ? null
                : contractTable.getSelectionModel().getSelectedItem().id();
        AccountTask.run(screen, statusMessage, () -> new Object[] {service.contracts(owner),
                service.candidates(owner), service.templates(owner)}, data -> {
            @SuppressWarnings("unchecked") var contracts = (java.util.List<ContractViewDao.Row>) data[0];
            @SuppressWarnings("unchecked") var candidates = (java.util.List<ContractViewDao.Candidate>) data[1];
            @SuppressWarnings("unchecked") var templates = (java.util.List<ContractTemplateDao.Template>) data[2];
            contractTable.getItems().setAll(contracts);
            candidateTable.getItems().setAll(candidates);
            templateTable.getItems().setAll(templates);
            if (keepContract != null) {
                contracts.stream().filter(row -> row.id() == keepContract).findFirst()
                        .ifPresent(row -> contractTable.getSelectionModel().select(row));
            }
            updateContractButtons(contractTable.getSelectionModel().getSelectedItem());
        });
    }

    // ---- Ugovori ----

    private void run(java.util.concurrent.Callable<Void> work, String done) {
        AccountTask.run(screen, statusMessage, work, ignored -> {
            AccountTask.success(statusMessage, done);
            refresh();
        });
    }

    @FXML private void onGeneratePdf() {
        var row = contractTable.getSelectionModel().getSelectedItem();
        if (row == null) return;
        run(() -> {
            service.generatePdf(owner, row.id());
            return null;
        }, "PDF ugovora " + row.number() + " je napravljen.");
    }

    @FXML private void onDownloadPdf() {
        var row = contractTable.getSelectionModel().getSelectedItem();
        if (row == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Spremi ugovor");
        chooser.setInitialFileName(row.number() + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));
        var file = chooser.showSaveDialog(screen.getScene().getWindow());
        if (file == null) return;
        run(() -> {
            service.downloadPdf(owner, row.id(), file.toPath());
            return null;
        }, "Ugovor je spremljen.");
    }

    @FXML private void onSigned() {
        var row = contractTable.getSelectionModel().getSelectedItem();
        if (row == null) return;
        DatePicker date = new DatePicker(LocalDate.now());
        VBox form = new VBox(8, new Label("Datum potpisivanja ugovora " + row.number()), date);
        FormDialog.show(screen.getScene().getWindow(), "Potpisan ugovor", form, 0, date::getValue,
                signed -> service.markSigned(owner, row.id(), signed), this::refresh);
    }

    @FXML private void onActivate() {
        var row = contractTable.getSelectionModel().getSelectedItem();
        if (row == null) return;
        run(() -> {
            service.activate(owner, row.id());
            return null;
        }, "Ugovor je aktivan.");
    }

    @FXML private void onComplete() {
        var row = contractTable.getSelectionModel().getSelectedItem();
        if (row == null) return;
        run(() -> {
            service.complete(owner, row.id());
            return null;
        }, "Ugovor je završen.");
    }

    @FXML private void onTerminate() {
        var row = contractTable.getSelectionModel().getSelectedItem();
        if (row == null) return;
        var confirm = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION,
                "Raskinuti ugovor " + row.number() + "? Ova promjena se ne može vratiti.",
                javafx.scene.control.ButtonType.OK, javafx.scene.control.ButtonType.CANCEL);
        confirm.initOwner(screen.getScene().getWindow());
        if (confirm.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL) != javafx.scene.control.ButtonType.OK) {
            return;
        }
        run(() -> {
            service.terminate(owner, row.id());
            return null;
        }, "Ugovor je raskinut.");
    }

    // ---- Dobitnici ----

    @FXML private void onCreate() {
        var candidate = candidateTable.getSelectionModel().getSelectedItem();
        if (candidate == null) return;
        ComboBox<ContractTemplateDao.Template> template = new ComboBox<>();
        template.getItems().setAll(templateTable.getItems().stream()
                .filter(ContractTemplateDao.Template::active).toList());
        if (template.getItems().isEmpty()) {
            AccountTask.message(statusMessage, "Prvo dodajte šablon ugovora (tab Šabloni).", true);
            return;
        }
        template.getSelectionModel().selectFirst();
        template.setMaxWidth(Double.MAX_VALUE);
        DatePicker date = new DatePicker(LocalDate.now());
        TextField monthly = new TextField();
        monthly.setPromptText("npr. 150,00");
        TextField installments = new TextField("10");
        VBox form = new VBox(8,
                new Label("Ugovor za: " + candidate.student() + " (" + candidate.category() + ")"),
                new Label("Šablon"), template, new Label("Datum ugovora"), date,
                new Label("Mjesečni iznos (KM)"), monthly, new Label("Broj rata"), installments);
        record Terms(ContractTemplateDao.Template template, LocalDate date, BigDecimal monthly, int installments) {}
        FormDialog.show(screen.getScene().getWindow(), "Novi ugovor", form, 0, () -> {
            if (template.getValue() == null) throw new IllegalArgumentException("Odaberite šablon.");
            return new Terms(template.getValue(), date.getValue(), ContractLabels.parseAmount(monthly.getText()),
                    ContractLabels.parseInt(installments.getText(), "Unesite ispravan broj rata."));
        }, terms -> service.create(owner, candidate.itemId(), terms.template().id(), terms.date(), terms.monthly(),
                terms.installments()), this::refresh);
    }

    // ---- Šabloni ----

    @FXML private void onNewTemplate() {
        openTemplateDialog(ContractTemplates.DEFAULT_NAME, ContractTemplates.DEFAULT_TEXT);
    }

    @FXML private void onNewVersion() {
        var selected = templateTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AccountTask.message(statusMessage, "Odaberite šablon čiju novu verziju želite napraviti.", true);
            return;
        }
        openTemplateDialog(selected.name(), selected.content());
    }

    private void openTemplateDialog(String name, String content) {
        TextField title = new TextField(name);
        TextArea text = new TextArea(content);
        text.setWrapText(true);
        text.setPrefRowCount(16);
        Label help = new Label("Placeholderi: " + String.join(", ", new java.util.TreeSet<>(
                org.example.service.ContractRenderer.PLACEHOLDERS).stream().map(p -> "{{" + p + "}}").toList()));
        help.setWrapText(true);
        help.getStyleClass().add("secondary");
        VBox form = new VBox(8, new Label("Naziv šablona"), title, new Label("Tekst (prvi red je naslov)"), text, help);
        record Draft(String name, String content) {}
        FormDialog.show(screen.getScene().getWindow(), "Šablon ugovora", form, 480,
                () -> new Draft(title.getText(), text.getText()),
                draft -> service.saveTemplate(owner, draft.name(), draft.content()), this::refresh);
    }

    @FXML private void onPreviewTemplate() {
        var selected = templateTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AccountTask.message(statusMessage, "Odaberite šablon čiji pregled želite.", true);
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Spremi pregled šablona");
        chooser.setInitialFileName("pregled-sablona.pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));
        var file = chooser.showSaveDialog(screen.getScene().getWindow());
        if (file == null) return;
        AccountTask.run(screen, statusMessage, () -> {
            service.previewTemplate(owner, selected.id(), file.toPath());
            return null;
        }, ignored -> {
            AccountTask.success(statusMessage, "Pregled je spremljen: " + file.getName());
            try {
                java.awt.Desktop.getDesktop().open(file);
            } catch (Exception ignoredOpen) {
                // Pregled je spremljen, samo se nije otvorio automatski.
            }
        });
    }

    @FXML private void onDeactivateTemplate() {
        var selected = templateTable.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        run(() -> {
            service.deactivateTemplate(owner, selected.id());
            return null;
        }, "Šablon je deaktiviran.");
    }
}
