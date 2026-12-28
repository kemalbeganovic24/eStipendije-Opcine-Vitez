package org.example.controller;

import javafx.fxml.FXML;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.stage.FileChooser;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.example.controller.KonkursForms.Choice;
import org.example.model.CiklusStudija;
import org.example.model.HouseholdMember;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;
import org.example.model.SupplementRequest;
import org.example.service.ApplicationDraft;
import org.example.service.ApplicationDraft.Changes;
import org.example.service.ApplicationDraft.Contact;
import org.example.service.ApplicationDraft.Studies;
import org.example.service.ApplicationService;
import org.example.service.Authorization;
import org.example.service.DraftRules;
import org.example.util.DateTimes;
import org.example.util.ThemeManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

public class ApplicationController {
    @FXML private VBox screen;
    @FXML private GridPane steps;
    @FXML private Label draftLabel;
    @FXML private TitledPane supplementPane;
    @FXML private VBox supplementRequests;
    @FXML private Label supplementStatus;
    @FXML private Button retry;
    @FXML private ScrollPane scroll;
    @FXML private VBox personal;
    @FXML private VBox education;
    @FXML private VBox family;
    @FXML private VBox documents;
    @FXML private ComboBox<Choice<Konkurs>> competition;
    @FXML private Label deadline;
    @FXML private VBox categoryBox;
    @FXML private ComboBox<Choice<Kategorija>> category;
    @FXML private Label categoryInfo;
    @FXML private VBox identity;
    @FXML private Label fullName;
    @FXML private Label personalInfo;
    @FXML private TextField parent;
    @FXML private TextField phone;
    @FXML private TextField address;
    @FXML private TextField town;
    @FXML private TextField municipality;
    @FXML private TextField university;
    @FXML private TextField faculty;
    @FXML private TextField program;
    @FXML private ComboBox<CiklusStudija> cycle;
    @FXML private ComboBox<Integer> year;
    @FXML private TextField average;
    @FXML private Label minimum;
    @FXML private VBox members;
    @FXML private Label memberCount;
    @FXML private Label totalIncome;
    @FXML private Label averageIncome;
    @FXML private Label incomeError;
    @FXML private VBox attachments;
    @FXML private Label status;
    @FXML private HBox actions;
    @FXML private Button back;
    @FXML private Button next;
    @FXML private Button save;
    @FXML private Button submit;

    private final ApplicationService service = new ApplicationService();
    private SessionUser actor;
    private ApplicationDraft draft;
    private DraftAttachments files;
    private List<VBox> pages;
    private int step;
    private long nextMemberKey;
    private boolean restoring;

    @FXML
    private void initialize() {
        actor = Authorization.require(Role.STUDENT);
        pages = List.of(personal, education, family, documents);
        files = new DraftAttachments(attachments, screen, status);
        // Bez keširanja prethodnog koraka pri promjeni sadržaja ili teme.
        scroll.skinProperty().addListener((observable, old, skin) -> {
            Node viewport = scroll.lookup(".viewport");
            if (viewport != null) {
                viewport.setCache(false);
            }
        });
        scroll.addEventFilter(ActionEvent.ACTION, event -> clearSuccess());
        scroll.addEventFilter(KeyEvent.KEY_TYPED, event -> clearSuccess());
        cycle.getItems().setAll(CiklusStudija.values());
        year.getItems().setAll(IntStream.rangeClosed(1, Studies.MAX_YEAR).boxed().toList());
        category.valueProperty().addListener((observable, old, selected) -> {
            show(categoryInfo, selected != null);
            if (selected != null) {
                Kategorija choice = selected.value();
                String description = KonkursForms.text(choice.getOpis());
                String average = choice.getMinProsjek() == null ? "" : "   ·   Minimalni prosjek: "
                        + KonkursLabels.number(choice.getMinProsjek()).replace('.', ',');
                categoryInfo.setText((description.isBlank() ? "" : description + "\n")
                        + "Kvota stipendija: " + choice.getKvotaStipendija() + average);
            }
        });
        competition.valueProperty().addListener((observable, old, selected) -> {
            if (restoring || selected == null) {
                return;
            }
            if (draft != null && !confirmSwitch()) {
                restoring = true;
                competition.setValue(old);
                restoring = false;
                return;
            }
            reset();
            AccountTask.run(screen, status, () -> service.open(actor, selected.value().getId()), this::fill);
        });
        showStep(0);
        onLoad();
    }

    private boolean confirmSwitch() {
        ButtonType change = new ButtonType("Promijeni konkurs", ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Nesačuvane izmjene će biti izgubljene.",
                change, new ButtonType("Odustani", ButtonBar.ButtonData.CANCEL_CLOSE));
        alert.initOwner(screen.getScene().getWindow());
        alert.setHeaderText("Želite li promijeniti konkurs?");
        alert.setTitle("Promjena konkursa");
        ThemeManager.apply(alert.getDialogPane());
        return alert.showAndWait().orElse(null) == change;
    }

    private record StudentOverview(List<Konkurs> available, List<SupplementRequest> requests) {}

    @FXML
    private void onRefreshSupplements() {
        AccountTask.run(screen, supplementStatus, () -> service.supplementRequests(actor), this::showSupplementRequests);
    }

    private void showSupplementRequests(List<SupplementRequest> requests) {
        supplementRequests.getChildren().clear();
        supplementPane.setText("Zahtjevi za dopunu (" + requests.size() + ")");
        supplementPane.getStyleClass().remove("has-requests");
        if (!requests.isEmpty()) supplementPane.getStyleClass().add("has-requests");
        if (requests.isEmpty()) {
            supplementPane.setExpanded(false);
            supplementRequests.getChildren().add(supplementLabel("Nema neriješenih zahtjeva za dopunu.", "secondary"));
            return;
        }
        supplementPane.setExpanded(true);
        for (SupplementRequest request : requests) {
            boolean expired = request.deadline() == null || DateTimes.nowUtc().isAfter(request.deadline());
            Label title = supplementLabel(request.competition() + " · " + request.protocol(), "title");
            Label file = supplementLabel(request.documentType() + " — " + request.fileName()
                    + " (verzija " + request.version() + ")", "field-label");
            Label state = supplementLabel("Status: Dopuna tražena", "badge");
            Label reason = supplementLabel("Razlog: " + request.reason(), "secondary");
            Label deadlineLabel = supplementLabel(request.deadline() == null ? "Rok dopune nije definisan."
                    : "Rok dopune: " + DateTimes.formatDateTime(request.deadline())
                    + (expired ? " (istekao)" : ""), expired ? "error" : "secondary");
            Button replace = new Button("Dostavi zamjenski PDF");
            replace.getStyleClass().add("primary");
            replace.setDisable(expired || request.version() >= 65535);
            replace.setOnAction(event -> onReplaceSupplement(request));
            VBox card = new VBox(7, title, state, file, reason, deadlineLabel, replace);
            card.getStyleClass().add("card");
            supplementRequests.getChildren().add(card);
        }
    }

    private static Label supplementLabel(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }

    private void onReplaceSupplement(SupplementRequest request) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Odaberite zamjenski PDF");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokumenti", "*.pdf", "*.PDF"));
        var selected = chooser.showOpenDialog(screen.getScene().getWindow());
        if (selected == null) return;
        ButtonType confirm = new ButtonType("Dostavi", ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Dostaviti „" + selected.getName() + "” kao novu verziju? Prethodna verzija i napomena ostaju u historiji.",
                confirm, ButtonType.CANCEL);
        alert.initOwner(screen.getScene().getWindow());
        alert.setTitle("Dostavljanje dopune");
        alert.setHeaderText(request.documentType());
        ThemeManager.apply(alert.getDialogPane());
        if (alert.showAndWait().orElse(null) != confirm) return;
        AccountTask.run(screen, supplementStatus,
                () -> service.replaceSupplement(actor, request.documentId(), selected.toPath()), result -> {
                    showSupplementRequests(result.remaining());
                    supplementPane.setExpanded(true);
                    AccountTask.success(supplementStatus, result.status() == StatusPrijave.U_PROVJERI
                            ? "Sve dopune ove prijave su dostavljene. Prijava je ponovo u provjeri."
                            : "Zamjenski PDF je dostavljen. Za ovu prijavu još postoje zahtjevi za dopunu.");
                });
    }

    @FXML
    private void onLoad() {
        competition.setValue(null);
        competition.getItems().clear();
        AccountTask.run(screen, status, () -> new StudentOverview(service.available(actor),
                service.supplementRequests(actor)), overview -> {
            showSupplementRequests(overview.requests());
            List<Konkurs> available = overview.available();
            for (Konkurs k : available) {
                String title = k.getNaziv().contains(k.getAkademskaGodina()) ? k.getNaziv()
                        : k.getNaziv() + " · " + k.getAkademskaGodina();
                competition.getItems().add(new Choice<>(title, k));
            }
            if (available.isEmpty()) {
                AccountTask.message(status, "Trenutno nema otvorenih konkursa za koje možete unijeti prijavu.", false);
            } else if (available.size() == 1) {
                competition.getSelectionModel().selectFirst();
            }
        });
    }

    private void reset() {
        draft = null;
        for (Node node : List.of(identity, categoryBox, actions, draftLabel, deadline)) {
            show(node, false);
        }
        show(retry, true);
    }

    private void fill(ApplicationDraft loaded) {
        draft = loaded;
        files.reset(draft);
        var app = draft.application();
        var student = draft.student();
        draftLabel.setText(app.getId() == null ? "Novi nacrt" : "Nacrt");
        deadline.setText("Rok za prijavu  ·  " + DateTimes.formatDateTime(competition.getValue().value().getDatumDo()));
        category.setValue(null);
        category.getItems().clear();
        for (Kategorija k : draft.categories()) {
            var option = new Choice<>(k.getNaziv(), k);
            category.getItems().add(option);
            if (k.getId().equals(app.getKategorijaId())) {
                category.setValue(option);
            }
        }
        if (draft.categories().size() == 1) {
            category.getSelectionModel().selectFirst();
        }
        fullName.setText(actor.fullName());
        personalInfo.setText("JMBG  " + student.getJmbg() + "    ·    Rođenje  "
                + student.getDatumRodjenja().format(DateTimeFormatter.ofPattern("dd.MM.uuuu."))
                + (actor.email() == null ? "" : "    ·    " + actor.email()));
        parent.setText(student.getImeRoditelja());
        phone.setText(student.getTelefon());
        address.setText(student.getAdresa());
        town.setText(student.getMjesto());
        municipality.setText(student.getOpcina());
        university.setText(app.getUniverzitetSnapshot());
        faculty.setText(app.getFakultetSnapshot());
        program.setText(app.getSmjerSnapshot());
        cycle.setValue(app.getCiklusStudijaSnapshot());
        Integer savedYear = app.getGodinaStudijaSnapshot();
        year.setValue(year.getItems().contains(savedYear) ? savedYear : null);
        average.setText(KonkursLabels.number(app.getProsjekOcjenaSnapshot()).replace('.', ','));
        members.getChildren().clear();
        nextMemberKey = -1;
        draft.members().forEach(this::addMember);
        for (Node node : List.of(identity, categoryBox, actions, draftLabel, deadline)) {
            show(node, true);
        }
        show(retry, false);
        showStep(step);
        if (draft.categories().isEmpty()) {
            AccountTask.message(status, "Ovaj konkurs nema aktivnih kategorija.", true);
        }
    }

    private void showStep(int index) {
        step = index;
        clearMessage();
        for (int i = 0; i < pages.size(); i++) {
            show(pages.get(i), i == step);
            var styles = steps.getChildren().get(i).getStyleClass();
            styles.remove("active");
            if (i == step) {
                styles.add("active");
            }
        }
        boolean last = step == pages.size() - 1;
        show(back, step > 0);
        show(next, !last);
        show(submit, last);
        if (last) {
            files.display(categoryId(), studies(), household());
        } else if (step == 1) {
            var grade = category.getValue().value().getMinProsjek();
            minimum.setText(grade == null ? "" : "Minimalni prosjek za kategoriju je " + grade.toPlainString().replace('.', ',') + ".");
            show(minimum, grade != null);
        }
        scroll.setVvalue(0);
    }

    @FXML
    private void onNext() {
        try {
            switch (step) {
                case 0 -> {
                    categoryId();
                    contact().validated();
                }
                case 1 -> studies().validated();
                case 2 -> DraftRules.validateHousehold(household());
                default -> { return; }
            }
            showStep(step + 1);
        } catch (IllegalArgumentException error) {
            AccountTask.message(status, error.getMessage(), true);
        }
    }

    @FXML
    private void onBack() {
        if (step > 0) {
            showStep(step - 1);
        }
    }

    @FXML
    private void onAddMember() {
        addMember(new HouseholdMember(nextMemberKey--, "", null, 0, null, false, List.of()));
        clearMessage();
        scroll.setVvalue(1);
    }

    private void addMember(HouseholdMember member) {
        members.getChildren().add(new HouseholdForm(member, () -> {
            members.getChildren().removeIf(node -> ((HouseholdForm) node).key() == member.key());
            updateIncomeSummary();
            clearMessage();
        }, this::updateIncomeSummary));
        updateIncomeSummary();
    }

    private void updateIncomeSummary() {
        int count = members.getChildren().size();
        memberCount.setText(Integer.toString(count));
        try {
            BigDecimal total = members.getChildren().stream().map(node -> ((HouseholdForm) node).monthlyIncome())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            totalIncome.setText(money(total));
            averageIncome.setText(count == 0 ? "—" : money(total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)));
            show(incomeError, false);
        } catch (IllegalArgumentException error) {
            totalIncome.setText("—");
            averageIncome.setText("—");
            incomeError.setText(error.getMessage());
            show(incomeError, true);
        }
    }

    private static String money(BigDecimal value) {
        return String.format(Locale.GERMANY, "%,.2f KM", value);
    }

    private long categoryId() {
        if (category.getValue() == null) {
            throw new IllegalArgumentException("Odaberite kategoriju stipendije.");
        }
        return category.getValue().value().getId();
    }

    private Contact contact() {
        return new Contact(parent.getText(), address.getText(), town.getText(), municipality.getText(), phone.getText());
    }

    private Studies studies() {
        return new Studies(university.getText(), faculty.getText(), program.getText(), cycle.getValue(), year.getValue(),
                DraftRules.decimal(average.getText(), "Prosjek"));
    }

    private List<HouseholdMember> household() {
        return members.getChildren().stream().map(node -> ((HouseholdForm) node).read()).toList();
    }

    @FXML
    private void onSave() {
        int validating = 0;
        try {
            var app = draft.application();
            long selectedCategory = categoryId();
            Contact validatedContact = contact().validated();
            validating = 1;
            Studies validatedStudies = studies().validated();
            validating = 2;
            Changes input = new Changes(app.getKonkursId(), selectedCategory, app.getId(), app.getAzuriranAt(),
                    draft.student().getAzuriranAt(), validatedContact, validatedStudies,
                    household(), files.uploads(), files.removals());
            DraftRules.validateHousehold(input.members());
            AccountTask.run(screen, status, () -> service.save(actor, input), saved -> {
                fill(saved);
                AccountTask.success(status, "Nacrt je sačuvan. Prijava još nije podnesena.");
            });
        } catch (IllegalArgumentException error) {
            if (validating != step) showStep(validating);
            AccountTask.message(status, error.getMessage(), true);
        }
    }
    @FXML
    private void onSubmit() {
        try {
            var app = draft.application();
            Changes input = new Changes(app.getKonkursId(), categoryId(), app.getId(), app.getAzuriranAt(),
                    draft.student().getAzuriranAt(), contact().validated(), studies().validated(),
                    household(), files.uploads(), files.removals());
            DraftRules.validateHousehold(input.members());
            ButtonType confirm = new ButtonType("Podnesi", ButtonBar.ButtonData.OK_DONE);
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                    "Nakon podnošenja prijavu više nećete moći mijenjati.",
                    confirm, new ButtonType("Odustani", ButtonBar.ButtonData.CANCEL_CLOSE));
            alert.initOwner(screen.getScene().getWindow());
            alert.setHeaderText("Podnijeti prijavu?");
            alert.setTitle("Podnošenje prijave");
            ThemeManager.apply(alert.getDialogPane());
            if (alert.showAndWait().orElse(null) != confirm) {
                return;
            }
            AccountTask.run(screen, status, () -> {
                service.save(actor, input);
                return service.submit(actor, input.competitionId());
            }, submitted -> {
                restoring = true;
                competition.setValue(null);
                competition.getItems().removeIf(item -> item.value().getId().equals(input.competitionId()));
                restoring = false;
                reset();
                AccountTask.success(status, "Prijava je podnesena. Broj protokola: " + submitted.getBrojProtokola());
            });
        } catch (IllegalArgumentException error) {
            AccountTask.message(status, error.getMessage(), true);
        }
    }

    private void clearMessage() {
        AccountTask.message(status, "", false);
    }

    private void clearSuccess() {
        if (status.getStyleClass().contains("success")) {
            clearMessage();
        }
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
