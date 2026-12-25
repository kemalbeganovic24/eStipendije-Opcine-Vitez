package org.example.controller;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.example.controller.KonkursForms.Choice;
import org.example.model.AuthUser;
import org.example.model.IzvorBodovanja;
import org.example.model.Kategorija;
import org.example.model.KomisijaClan;
import org.example.model.Konkurs;
import org.example.model.Kriterij;
import org.example.model.PredlozakKategorije;
import org.example.model.RequiredDocument;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.SkalaInterval;
import org.example.model.StatusKonkursa;
import org.example.model.TipDokumenta;
import org.example.model.TipKriterija;
import org.example.service.KonkursService;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.example.util.ThemeManager;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Administrator postavlja konkurs: osnovni podaci, kategorije, kriteriji, dokumenti, komisija i status. */
public class CompetitionsController {

    private record Detail(Konkurs competition, List<Kategorija> categories, List<Kriterij> criteria,
                          List<RequiredDocument> requirements, List<KomisijaClan> committee,
                          List<AuthUser> appointable, List<TipDokumenta> types, List<String> problems) {
    }

    @FXML private VBox screen;
    @FXML private Label competitionCount;
    @FXML private Label status;
    @FXML private TextField searchField;
    @FXML private ComboBox<Choice<StatusKonkursa>> statusFilter;
    @FXML private ComboBox<Choice<String>> yearFilter;
    @FXML private Label emptyList;
    @FXML private Button editCompetitionButton;
    @FXML private Button deleteCompetitionButton;
    @FXML private TableView<Konkurs> competitionsTable;

    @FXML private VBox detail;
    @FXML private Label detailTitle;
    @FXML private Label detailStatus;
    @FXML private Label detailSummary;
    @FXML private Label readiness;
    @FXML private Button statusButton;

    @FXML private Button addTemplatesButton;
    @FXML private Button addCategoryButton;
    @FXML private Label quotaSummary;
    @FXML private Label categoryDescription;
    @FXML private Button editCategoryButton;
    @FXML private Button deleteCategoryButton;
    @FXML private TableView<Kategorija> categoriesTable;

    @FXML private Button addCriterionButton;
    @FXML private Button editCriterionButton;
    @FXML private Button scaleButton;
    @FXML private Button deleteCriterionButton;
    @FXML private TableView<Kriterij> criteriaTable;

    @FXML private Button addRequirementButton;
    @FXML private Button documentTemplateButton;
    @FXML private ComboBox<Choice<Long>> requirementFilter;
    @FXML private Label requirementInfo;
    private List<RequiredDocument> requirements = List.of();
    @FXML private Button editRequirementButton;
    @FXML private Button deleteRequirementButton;
    @FXML private TableView<RequiredDocument> requirementsTable;

    @FXML private ComboBox<KonkursForms.Choice<Long>> memberChoice;
    @FXML private Button appointButton;
    @FXML private Button removeMemberButton;
    @FXML private TableView<KomisijaClan> committeeTable;

    private final KonkursService service = new KonkursService();
    private final ObservableList<Konkurs> allCompetitions = FXCollections.observableArrayList();
    private final FilteredList<Konkurs> filteredCompetitions = new FilteredList<>(allCompetitions);
    private final SimpleBooleanProperty structureEditable = new SimpleBooleanProperty(false);
    private final SimpleBooleanProperty committeeEditable = new SimpleBooleanProperty(false);

    private Konkurs current;
    private boolean updatingList;
    private List<IzvorBodovanja> sources = List.of();
    private List<TipDokumenta> documentTypes = List.of();
    private Map<Long, String> categoryNames = new HashMap<>();

    @FXML
    private void initialize() {
        SessionUser actor = Session.getCurrentUser();
        if (actor == null || actor.role() != Role.ADMIN) {
            throw new SecurityException("Nemate pravo na ovu radnju.");
        }
        setOpen(detail, false);
        configureFilters();
        buildTables();
        bindButtons();

        competitionsTable.getSelectionModel().selectedItemProperty().addListener((observable, before, selected) -> {
            if (updatingList) {
                return;
            }
            if (selected == null) {
                current = null;
                setOpen(detail, false);
            } else {
                loadDetail(selected.getId(), null);
            }
        });

        AccountTask.run(screen, status, service::listScoringSources, loadedSources -> {
            sources = loadedSources;
            refreshList(null, null);
        });
    }

    // ------------------------------------------------------------------ pretraga i filteri

    private void configureFilters() {
        SortedList<Konkurs> sorted = new SortedList<>(filteredCompetitions);
        sorted.comparatorProperty().bind(competitionsTable.comparatorProperty());
        competitionsTable.setItems(sorted);

        statusFilter.getItems().add(new Choice<>("Svi statusi", null));
        for (StatusKonkursa state : StatusKonkursa.values()) {
            statusFilter.getItems().add(new Choice<>(KonkursLabels.status(state), state));
        }
        statusFilter.getSelectionModel().selectFirst();
        yearFilter.getItems().add(new Choice<>("Sve godine", null));
        yearFilter.getSelectionModel().selectFirst();

        searchField.textProperty().addListener((obs, before, after) -> applyFilters());
        statusFilter.valueProperty().addListener((obs, before, after) -> applyFilters());
        yearFilter.valueProperty().addListener((obs, before, after) -> applyFilters());
    }

    private void updateYears(List<Konkurs> competitions) {
        Choice<String> previous = yearFilter.getValue();
        var years = yearFilter.getItems();
        years.clear();
        years.add(new Choice<>("Sve godine", null));
        competitions.stream().map(Konkurs::getAkademskaGodina)
                .filter(year -> year != null && !year.isBlank())
                .distinct().sorted(Comparator.reverseOrder())
                .forEach(year -> years.add(new Choice<>(year, year)));
        yearFilter.setValue(years.contains(previous) ? previous : years.getFirst());
    }

    private void applyFilters() {
        if (updatingList) {
            return;
        }
        Konkurs selected = competitionsTable.getSelectionModel().getSelectedItem();
        updateRows(selected == null ? null : selected.getId(), this::filterRows);
    }

    private void filterRows() {
        filteredCompetitions.setPredicate(new KonkursFilter(searchField.getText(),
                statusFilter.getValue().value(), yearFilter.getValue().value()));
    }

    @FXML
    private void onClearFilters() {
        searchField.clear();
        statusFilter.getSelectionModel().selectFirst();
        yearFilter.getSelectionModel().selectFirst();
        searchField.requestFocus();
    }

    // ------------------------------------------------------------------ tabele i dugmad

    private static <T> void nameColumn(TableView<T> table, Function<T, String> name, double width) {
        var nameColumn = column(table, "Naziv", name);
        nameColumn.setPrefWidth(width);
        nameColumn.setCellFactory(col -> new TableCell<>() {
            private final Tooltip tooltip = new Tooltip();

            @Override
            protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                setText(empty ? null : name);
                tooltip.setText(name);
                setTooltip(empty ? null : tooltip);
            }
        });
    }

    private void buildTables() {
        nameColumn(competitionsTable, Konkurs::getNaziv, 240);
        var yearColumn = column(competitionsTable, "Akademska godina", Konkurs::getAkademskaGodina);
        yearColumn.setPrefWidth(140);
        yearColumn.setMinWidth(98);
        yearColumn.textProperty().bind(Bindings.when(yearColumn.widthProperty().lessThan(145))
                .then("Godina").otherwise("Akademska godina"));
        column(competitionsTable, "Prijave od", c -> DateTimes.formatDate(c.getDatumOd())).setMinWidth(103);
        column(competitionsTable, "Prijave do", c -> DateTimes.formatDate(c.getDatumDo())).setMinWidth(103);
        TableColumn<Konkurs, String> statusColumn = column(competitionsTable, "Status",
                c -> KonkursLabels.status(c.getStatus()));
        statusColumn.setMinWidth(110);
        statusColumn.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                if (empty || text == null) {
                    setGraphic(null);
                    return;
                }
                badge.getStyleClass().setAll("label", "badge", "Otvoren".equals(text) ? "active" : "inactive");
                badge.setText(text);
                setGraphic(badge);
            }
        });
        competitionsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        competitionCount.textProperty().bind(Bindings.createStringBinding(() -> {
            int count = competitionsTable.getItems().size();
            return count + (count == 1 ? " konkurs" : " konkursa");
        }, competitionsTable.getItems()));

        nameColumn(categoriesTable, Kategorija::getNaziv, 350);
        column(categoriesTable, "Kvota", c -> String.valueOf(c.getKvotaStipendija())).setMinWidth(72);
        column(categoriesTable, "Min. prosjek", c -> c.getMinProsjek() == null ? "—"
                : KonkursLabels.number(c.getMinProsjek())).setMinWidth(112);
        column(categoriesTable, "Aktivna", c -> KonkursLabels.yesNo(c.isAktivna())).setMinWidth(80);
        categoriesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        var category = categoriesTable.getSelectionModel().selectedItemProperty();
        categoryDescription.textProperty().bind(Bindings.createStringBinding(
                () -> category.get() == null ? "" : KonkursForms.text(category.get().getOpis()), category));
        categoryDescription.managedProperty().bind(categoryDescription.textProperty().isNotEmpty());

        column(criteriaTable, "Naziv", Kriterij::getNaziv);
        column(criteriaTable, "Kategorija", k -> k.getKategorijaId() == null ? "Cijeli konkurs"
                : categoryNames.getOrDefault(k.getKategorijaId(), ""));
        column(criteriaTable, "Tip", k -> KonkursLabels.criterionType(k.getTipKriterija()));
        column(criteriaTable, "Izvor", k -> sourceName(k.getIzvorSifra()));
        column(criteriaTable, "Koef. / bodovi", k -> k.getTipKriterija() == TipKriterija.FORMULA
                ? "× " + KonkursLabels.number(k.getKoeficijent())
                : k.getTipKriterija() == TipKriterija.DA_NE ? KonkursLabels.number(k.getFiksniBodovi()) : "—");
        column(criteriaTable, "Max", k -> KonkursLabels.number(k.getMaxBodova()));
        column(criteriaTable, "Aktivan", k -> KonkursLabels.yesNo(k.isAktivan()));
        criteriaTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        column(requirementsTable, "Dokument", r -> documentName(r.getTipDokumentaId())).setPrefWidth(180);
        column(requirementsTable, "Kategorija", r -> r.getKategorijaId() == null ? "Cijeli konkurs"
                : categoryNames.getOrDefault(r.getKategorijaId(), ""));
        column(requirementsTable, "Obavezan", r -> r.isUslovan() ? "Uslovno" : KonkursLabels.yesNo(r.isObavezan()));
        column(requirementsTable, "Odnosi se na", r -> KonkursLabels.appliesTo(r.getOdnosiSeNa()));
        column(requirementsTable, "Godine", r -> r.getGodinaOd() == null && r.getGodinaDo() == null ? "Sve"
                : (r.getGodinaOd() == null ? "1" : r.getGodinaOd()) + "–" + (r.getGodinaDo() == null ? "8"
                : r.getGodinaDo()));
        column(requirementsTable, "Ciklus", r -> KonkursLabels.cycle(r.getCiklusStudija()));
        column(requirementsTable, "Aktivan", r -> KonkursLabels.yesNo(r.isAktivan()));
        requirementsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        requirementFilter.valueProperty().addListener((obs, old, next) -> filterRequirements());
        requirementsTable.getSelectionModel().selectedItemProperty().addListener((obs, old, r) ->
                requirementInfo.setText(r == null ? "" : documentName(r.getTipDokumentaId()) + " · "
                        + categoryNames.getOrDefault(r.getKategorijaId(), "Cijeli konkurs")
                        + (r.getNapomena() == null ? "" : "\n" + r.getNapomena())));

        column(committeeTable, "Ime i prezime", KomisijaClan::fullName);
        column(committeeTable, "Korisničko ime", KomisijaClan::korisnickoIme);
        column(committeeTable, "Status", m -> m.aktivan() ? "Aktivan" : "Uklonjen");
        column(committeeTable, "Imenovan", m -> DateTimes.formatDate(m.imenovanAt()));
        committeeTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private static <S> TableColumn<S, String> column(TableView<S> table, String title, Function<S, String> value) {
        TableColumn<S, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(KonkursForms.text(value.apply(cell.getValue()))));
        table.getColumns().add(column);
        return column;
    }

    private void bindButtons() {
        var competitionSelection = competitionsTable.getSelectionModel().selectedItemProperty();
        editCompetitionButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> competitionSelection.get() == null
                        || competitionSelection.get().getStatus() != StatusKonkursa.NACRT, competitionSelection));
        deleteCompetitionButton.disableProperty().bind(editCompetitionButton.disableProperty());

        addTemplatesButton.disableProperty().bind(structureEditable.not());
        addCategoryButton.disableProperty().bind(structureEditable.not());
        bindToSelection(editCategoryButton, categoriesTable, structureEditable);
        bindToSelection(deleteCategoryButton, categoriesTable, structureEditable);
        addCriterionButton.disableProperty().bind(structureEditable.not());
        bindToSelection(editCriterionButton, criteriaTable, structureEditable);
        bindToSelection(deleteCriterionButton, criteriaTable, structureEditable);
        var criterionSelection = criteriaTable.getSelectionModel().selectedItemProperty();
        scaleButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> criterionSelection.get() == null
                        || criterionSelection.get().getTipKriterija() != TipKriterija.SKALA, criterionSelection));
        addRequirementButton.disableProperty().bind(structureEditable.not());
        documentTemplateButton.disableProperty().bind(structureEditable.not().or(Bindings.isEmpty(categoriesTable.getItems())));
        bindToSelection(editRequirementButton, requirementsTable, structureEditable);
        bindToSelection(deleteRequirementButton, requirementsTable, structureEditable);

        var memberSelection = committeeTable.getSelectionModel().selectedItemProperty();
        appointButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> !committeeEditable.get() || memberChoice.getValue() == null, committeeEditable,
                memberChoice.valueProperty()));
        removeMemberButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> !committeeEditable.get() || memberSelection.get() == null || !memberSelection.get().aktivan(),
                committeeEditable, memberSelection));
    }

    private static <S> void bindToSelection(Button button, TableView<S> table, SimpleBooleanProperty editable) {
        var selection = table.getSelectionModel().selectedItemProperty();
        button.disableProperty().bind(Bindings.createBooleanBinding(
                () -> !editable.get() || selection.get() == null, editable, selection));
    }

    private String sourceName(String code) {
        for (IzvorBodovanja source : sources) {
            if (source.sifra().equals(code)) {
                return source.naziv();
            }
        }
        return code;
    }

    private String documentName(Integer id) {
        for (TipDokumenta type : documentTypes) {
            if (id != null && type.id() == id) {
                return type.naziv();
            }
        }
        return "";
    }

    // ------------------------------------------------------------------ učitavanje

    @FXML
    private void onRefresh() {
        refreshList(current == null ? null : current.getId(), null);
    }

    /** Promjena redova ne smije otvoriti detalje susjednog konkursa umjesto odabranog. */
    private void updateRows(Long keepId, Runnable change) {
        updatingList = true;
        try {
            var selection = competitionsTable.getSelectionModel();
            selection.clearSelection();
            change.run();
            if (keepId != null) {
                competitionsTable.getItems().stream()
                        .filter(competition -> keepId.equals(competition.getId()))
                        .findFirst().ifPresent(selection::select);
            }
            if (selection.isEmpty()) {
                current = null;
                setOpen(detail, false);
            }
        } finally {
            updatingList = false;
        }
    }

    private void refreshList(Long keepId, String message) {
        AccountTask.run(screen, status, service::listCompetitions, competitions -> {
            updateRows(keepId, () -> {
                updateYears(competitions);
                filterRows();
                allCompetitions.setAll(competitions);
                emptyList.setText(competitions.isEmpty() ? "Nema konkursa."
                        : "Nema konkursa koji odgovaraju pretrazi i filterima.");
            });
            if (keepId != null && !competitionsTable.getSelectionModel().isEmpty()) {
                loadDetail(keepId, message);
            } else if (message != null) {
                AccountTask.success(status, message);
            }
        });
    }

    private void loadDetail(long id, String message) {
        AccountTask.run(screen, status, () -> {
            Konkurs competition = service.getCompetition(id);
            return new Detail(competition, service.listCategories(id), service.listCriteria(id),
                    service.listRequirements(id), service.listCommittee(id), service.listAppointableUsers(), service.listDocumentTypes(),
                    competition.getStatus() == StatusKonkursa.NACRT ? service.checkReadyToOpen(id) : List.of());
        }, loaded -> {
            showDetail(loaded);
            if (message != null) {
                AccountTask.success(status, message);
            }
        });
    }

    private void showDetail(Detail loaded) {
        current = loaded.competition();
        StatusKonkursa state = current.getStatus();
        boolean draft = state == StatusKonkursa.NACRT;

        categoryNames = new HashMap<>();
        for (Kategorija category : loaded.categories()) {
            categoryNames.put(category.getId(), category.getNaziv());
        }

        detailTitle.setText(current.getNaziv() + " (" + current.getAkademskaGodina() + ")");
        detailStatus.getStyleClass().setAll("label", "badge", state == StatusKonkursa.OTVOREN ? "active" : "inactive");
        detailStatus.setText(KonkursLabels.status(state));
        detailSummary.setText("Prijave: " + DateTimes.formatDate(current.getDatumOd()) + " – "
                + DateTimes.formatDate(current.getDatumDo()) + "   ·   Budžet: "
                + KonkursLabels.number(current.getUkupanBudzet()) + " KM   ·   Stipendija: "
                + current.getBrojStipendija());

        if (draft && !loaded.problems().isEmpty()) {
            AccountTask.message(readiness, "Za otvaranje konkursa još nedostaje:\n• "
                    + String.join("\n• ", loaded.problems()), false);
        } else if (draft) {
            AccountTask.success(readiness, "Konkurs je spreman za otvaranje.");
        } else {
            AccountTask.message(readiness, "", false);
        }

        boolean canMove = draft || state == StatusKonkursa.OTVOREN;
        statusButton.setVisible(canMove);
        statusButton.setManaged(canMove);
        statusButton.setText(draft ? "Otvori konkurs" : "Zatvori konkurs");
        statusButton.setDisable(draft && !loaded.problems().isEmpty());

        structureEditable.set(draft);
        committeeEditable.set(draft || state == StatusKonkursa.OTVOREN || state == StatusKonkursa.ZATVOREN);

        categoriesTable.getItems().setAll(loaded.categories());
        long allocated = KonkursService.activeQuota(loaded.categories());
        quotaSummary.setText("Kvote aktivnih kategorija: " + allocated + " od " + current.getBrojStipendija()
                + "   ·   Neraspoređeno: " + (current.getBrojStipendija() - allocated));
        criteriaTable.getItems().setAll(loaded.criteria());
        documentTypes = loaded.types();
        requirements = loaded.requirements();
        var previous = requirementFilter.getValue();
        var options = requirementFilter.getItems();
        options.clear();
        options.add(new Choice<>("Sve kategorije", null));
        for (var category : loaded.categories()) {
            options.add(new Choice<>(category.getNaziv(), category.getId()));
        }
        requirementFilter.setValue(options.contains(previous) ? previous : options.getFirst());
        filterRequirements();
        committeeTable.getItems().setAll(loaded.committee());

        Set<Long> activeMembers = new HashSet<>();
        for (KomisijaClan member : loaded.committee()) {
            if (member.aktivan()) {
                activeMembers.add(member.korisnikId());
            }
        }
        memberChoice.getItems().clear();
        for (AuthUser account : loaded.appointable()) {
            if (!activeMembers.contains(account.user().getId())) {
                memberChoice.getItems().add(new KonkursForms.Choice<>(account.fullName() + " ("
                        + account.user().getKorisnickoIme() + ")", account.user().getId()));
            }
        }
        memberChoice.setValue(null);
        setOpen(detail, true);
    }

    // ------------------------------------------------------------------ konkurs

    @FXML
    private void onNewCompetition() {
        var form = KonkursForms.competition(null);
        FormDialog.show(window(), "Novi konkurs", form.node(), 480, form.reader(),
                input -> service.createCompetition(input), () -> refreshList(null, "Konkurs je kreiran kao nacrt."));
    }

    @FXML
    private void onEditCompetition() {
        Konkurs selected = competitionsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        long id = selected.getId();
        var form = KonkursForms.competition(selected);
        FormDialog.show(window(), "Osnovni podaci konkursa", form.node(), 480, form.reader(),
                input -> service.updateCompetition(id, input), () -> refreshList(id, "Podaci konkursa su spremljeni."));
    }

    @FXML
    private void onDeleteCompetition() {
        Konkurs selected = competitionsTable.getSelectionModel().getSelectedItem();
        if (selected == null || !confirm("Brisanje nacrta", "Obrisati nacrt „" + selected.getNaziv() + "”?")) {
            return;
        }
        long id = selected.getId();
        AccountTask.run(screen, status, () -> {
            service.deleteCompetition(id);
            return null;
        }, ignored -> refreshList(null, "Nacrt konkursa je obrisan."));
    }

    @FXML
    private void onChangeStatus() {
        if (current == null) {
            return;
        }
        long id = current.getId();
        boolean opening = current.getStatus() == StatusKonkursa.NACRT;
        StatusKonkursa target = opening ? StatusKonkursa.OTVOREN : StatusKonkursa.ZATVOREN;
        String question = opening
                ? "Otvoriti konkurs? Nakon otvaranja se osnovni podaci, kategorije, kriteriji i dokumenti više ne "
                + "mogu mijenjati."
                : "Zatvoriti konkurs? Nakon toga se prijave više ne mogu podnositi, a ovo se ne može poništiti.";
        if (!confirm(opening ? "Otvaranje konkursa" : "Zatvaranje konkursa", question)) {
            return;
        }
        AccountTask.run(screen, status, () -> {
            service.changeStatus(id, target);
            return null;
        }, ignored -> refreshList(id, opening ? "Konkurs je otvoren." : "Konkurs je zatvoren."));
    }

    // ------------------------------------------------------------------ kategorije

    @FXML
    private void onAddTemplates() {
        long id = current.getId();
        var existing = categoriesTable.getItems();
        if (Arrays.stream(PredlozakKategorije.values()).allMatch(template -> template.postojiU(existing))) {
            AccountTask.message(status, "Sve kategorije iz obrasca već su dodane.", false);
            return;
        }
        var form = KonkursForms.categoryTemplates(existing, current.getBrojStipendija()
                - KonkursService.activeQuota(existing));
        FormDialog.show(window(), "Kategorije iz prijavnih obrazaca 2025/2026", form.node(), 440, form.reader(),
                inputs -> service.addCategories(id, inputs),
                () -> loadDetail(id, "Odabrane kategorije su dodane."));
    }

    @FXML
    private void onAddCategory() {
        long id = current.getId();
        var form = KonkursForms.category(null);
        FormDialog.show(window(), "Nova kategorija", form.node(), 0, form.reader(),
                input -> service.addCategory(id, input), () -> loadDetail(id, "Kategorija je dodana."));
    }

    @FXML
    private void onEditCategory() {
        Kategorija selected = categoriesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        long id = current.getId();
        var form = KonkursForms.category(selected);
        FormDialog.show(window(), "Izmjena kategorije", form.node(), 0, form.reader(),
                input -> service.updateCategory(selected.getId(), input),
                () -> loadDetail(id, "Kategorija je spremljena."));
    }

    @FXML
    private void onDeleteCategory() {
        Kategorija selected = categoriesTable.getSelectionModel().getSelectedItem();
        if (selected == null || !confirm("Brisanje kategorije", "Obrisati kategoriju „" + selected.getNaziv() + "”?")) {
            return;
        }
        long id = current.getId();
        AccountTask.run(screen, status, () -> {
            service.deleteCategory(selected.getId());
            return null;
        }, ignored -> loadDetail(id, "Kategorija je obrisana."));
    }

    // ------------------------------------------------------------------ kriteriji

    @FXML
    private void onAddCriterion() {
        long id = current.getId();
        var form = KonkursForms.criterion(null, categoriesTable.getItems(), sources);
        FormDialog.show(window(), "Novi kriterij bodovanja", form.node(), 480, form.reader(),
                input -> service.addCriterion(id, input), () -> loadDetail(id,
                        "Kriterij je dodan. Ako je tip „Skala”, dodajte intervale (dugme „Skala…”)."));
    }

    @FXML
    private void onEditCriterion() {
        Kriterij selected = criteriaTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        long id = current.getId();
        var form = KonkursForms.criterion(selected, categoriesTable.getItems(), sources);
        FormDialog.show(window(), "Izmjena kriterija", form.node(), 480, form.reader(),
                input -> service.updateCriterion(selected.getId(), input),
                () -> loadDetail(id, "Kriterij je spremljen."));
    }

    @FXML
    private void onDeleteCriterion() {
        Kriterij selected = criteriaTable.getSelectionModel().getSelectedItem();
        if (selected == null || !confirm("Brisanje kriterija", "Obrisati kriterij „" + selected.getNaziv() + "”?")) {
            return;
        }
        long id = current.getId();
        AccountTask.run(screen, status, () -> {
            service.deleteCriterion(selected.getId());
            return null;
        }, ignored -> loadDetail(id, "Kriterij je obrisan."));
    }

    @FXML
    private void onScale() {
        Kriterij criterion = criteriaTable.getSelectionModel().getSelectedItem();
        if (criterion == null || criterion.getTipKriterija() != TipKriterija.SKALA) {
            return;
        }
        long criterionId = criterion.getId();
        long competitionId = current.getId();
        boolean editable = structureEditable.get();

        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(window());
        dialog.setTitle("Skala kriterija");
        dialog.setHeaderText(null);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CLOSE)).setText("Zatvori");

        TableView<SkalaInterval> table = new TableView<>();
        column(table, "Od", b -> KonkursLabels.number(b.odVrijednost()));
        column(table, "Do", b -> KonkursLabels.number(b.doVrijednost()));
        column(table, "Bodovi", b -> KonkursLabels.number(b.bodovi()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPrefHeight(240);

        Label message = new Label();
        message.setWrapText(true);
        message.setMaxWidth(440);
        message.getStyleClass().add("status-message");
        message.setVisible(false);
        message.setManaged(false);

        Button add = new Button("Dodaj interval");
        Button remove = new Button("Obriši");
        remove.getStyleClass().add("danger");
        add.setDisable(!editable);
        var selection = table.getSelectionModel().selectedItemProperty();
        remove.disableProperty().bind(Bindings.createBooleanBinding(
                () -> !editable || selection.get() == null, selection));

        Label title = new Label(criterion.getNaziv() + " (najviše " + KonkursLabels.number(criterion.getMaxBodova())
                + " bodova)");
        title.getStyleClass().add("title");
        VBox content = new VBox(10, title, new HBox(7, add, remove), table, message);
        content.setPrefWidth(460);
        dialog.getDialogPane().setContent(content);
        ThemeManager.apply(dialog.getDialogPane());

        Runnable reload = () -> AccountTask.run(content, message, () -> service.listScaleBands(criterionId),
                bands -> table.getItems().setAll(bands));
        add.setOnAction(event -> {
            var form = KonkursForms.scaleBand();
            FormDialog.show(content.getScene().getWindow(), "Novi interval", form.node(), 0, form.reader(),
                    band -> service.addScaleBand(criterionId, band.from(), band.to(), band.points()), reload);
        });
        remove.setOnAction(event -> {
            SkalaInterval selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                return;
            }
            AccountTask.run(content, message, () -> {
                service.deleteScaleBand(criterionId, selected.id());
                return null;
            }, ignored -> reload.run());
        });
        reload.run();
        dialog.showAndWait();
        loadDetail(competitionId, null);
    }

    // ------------------------------------------------------------------ dokumenti

    private void filterRequirements() {
        var filter = requirementFilter.getValue();
        requirementsTable.getSelectionModel().clearSelection();
        requirementsTable.getItems().setAll(requirements.stream()
                .filter(r -> filter == null || filter.value() == null || r.getKategorijaId() == null
                        || filter.value().equals(r.getKategorijaId())).toList());
    }

    @FXML
    private void onDocumentTemplate() {
        long id = current.getId();
        var form = KonkursForms.documentTemplate(categoriesTable.getItems(), requirementFilter.getValue().value());
        FormDialog.show(window(), "Dokumenti po kategoriji · 2025/2026", form.node(), 440, form.reader(),
                input -> service.applyDocumentTemplate(id, input.categoryId(), input.template()),
                () -> {
                    long selectedId = form.reader().get().categoryId();
                    requirementFilter.setValue(new Choice<>(categoryNames.get(selectedId), selectedId));
                    loadDetail(id, "Dodani su novi zahtjevi iz obrasca. Postojeći zahtjevi su sačuvani.");
                });
    }

    @FXML
    private void onAddRequirement() {
        long id = current.getId();
        var form = KonkursForms.requirement(null, categoriesTable.getItems(), documentTypes,
                requirementFilter.getValue().value());
        FormDialog.show(window(), "Novi zahtijevani dokument", form.node(), 480, form.reader(),
                input -> service.addRequirement(id, input), () -> loadDetail(id, "Dokument je dodan."));
    }

    @FXML
    private void onEditRequirement() {
        RequiredDocument selected = requirementsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        long id = current.getId();
        var form = KonkursForms.requirement(selected, categoriesTable.getItems(), documentTypes, null);
        FormDialog.show(window(), "Izmjena zahtijevanog dokumenta", form.node(), 480, form.reader(),
                input -> service.updateRequirement(selected.getId(), input),
                () -> loadDetail(id, "Dokument je spremljen."));
    }

    @FXML
    private void onDeleteRequirement() {
        RequiredDocument selected = requirementsTable.getSelectionModel().getSelectedItem();
        if (selected == null || !confirm("Brisanje dokumenta", "Obrisati zahtijevani dokument „"
                + documentName(selected.getTipDokumentaId()) + "”?")) {
            return;
        }
        long id = current.getId();
        AccountTask.run(screen, status, () -> {
            service.deleteRequirement(selected.getId());
            return null;
        }, ignored -> loadDetail(id, "Dokument je obrisan."));
    }

    // ------------------------------------------------------------------ komisija

    @FXML
    private void onAppoint() {
        KonkursForms.Choice<Long> choice = memberChoice.getValue();
        if (choice == null || current == null) {
            return;
        }
        long id = current.getId();
        long userId = choice.value();
        AccountTask.run(screen, status, () -> {
            service.appointCommitteeMember(id, userId);
            return null;
        }, ignored -> loadDetail(id, "Član komisije je imenovan."));
    }

    @FXML
    private void onRemoveMember() {
        KomisijaClan selected = committeeTable.getSelectionModel().getSelectedItem();
        if (selected == null || !confirm("Uklanjanje člana", "Ukloniti " + selected.fullName()
                + " iz komisije ovog konkursa?")) {
            return;
        }
        long id = current.getId();
        AccountTask.run(screen, status, () -> {
            service.removeCommitteeMember(id, selected.korisnikId());
            return null;
        }, ignored -> loadDetail(id, "Član komisije je uklonjen."));
    }

    // ------------------------------------------------------------------ pomoćno

    private Window window() {
        return screen.getScene().getWindow();
    }

    private boolean confirm(String title, String text) {
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        confirmation.initOwner(window());
        confirmation.setTitle(title);
        confirmation.setHeaderText(null);
        ThemeManager.apply(confirmation.getDialogPane());
        ((Button) confirmation.getDialogPane().lookupButton(ButtonType.OK)).setText("Potvrdi");
        ((Button) confirmation.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Odustani");
        return confirmation.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private static void setOpen(VBox box, boolean open) {
        box.setVisible(open);
        box.setManaged(open);
    }
}
