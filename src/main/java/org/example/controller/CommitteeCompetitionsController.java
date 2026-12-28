package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import org.example.model.*;
import org.example.service.Authorization;
import org.example.service.CommitteeCompetitionService;
import org.example.service.CommitteeWorkPolicy;
import org.example.util.DateTimes;
import org.example.util.Session;

import java.util.*;
import java.util.function.Function;

/** Separate read-only view; no administration actions are present in its FXML. */
public final class CommitteeCompetitionsController {
    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Label count;
    @FXML private TextField search;
    @FXML private ComboBox<KonkursForms.Choice<StatusKonkursa>> statusFilter;
    @FXML private TableView<Konkurs> competitions;
    @FXML private VBox detail;
    @FXML private Label detailTitle;
    @FXML private Label summary;
    @FXML private Label permission;
    @FXML private Label description;
    @FXML private TableView<Kategorija> categories;
    @FXML private TableView<Kriterij> criteria;
    @FXML private TableView<SkalaInterval> scales;
    @FXML private TableView<RequiredDocument> requirements;
    @FXML private TableView<KomisijaClan> committee;
    private final CommitteeCompetitionService service = new CommitteeCompetitionService();
    private SessionUser actor;
    private List<Konkurs> all = List.of();
    private CommitteeCompetitionService.Details current;
    private boolean updating;
    private final Map<Long, String> categoryNames = new HashMap<>();
    private final Map<String, String> sourceNames = new HashMap<>();
    private final Map<Integer, String> documentNames = new HashMap<>();

    @FXML private void initialize() {
        actor = Authorization.require(Role.KOMISIJA);
        column(competitions, "Naziv", Konkurs::getNaziv, 240);
        column(competitions, "Godina", Konkurs::getAkademskaGodina, 100);
        column(competitions, "Prijave do", k -> DateTimes.formatDate(k.getDatumDo()), 110);
        column(competitions, "Status", k -> KonkursLabels.status(k.getStatus()), 110);
        column(categories, "Naziv", Kategorija::getNaziv, 200);
        column(categories, "Kvota", k -> String.valueOf(k.getKvotaStipendija()), 80);
        column(categories, "Min. prosjek", k -> KonkursLabels.number(k.getMinProsjek()), 95);
        column(categories, "Aktivna", k -> KonkursLabels.yesNo(k.isAktivna()), 75);
        column(categories, "Opis", Kategorija::getOpis, 180);
        column(criteria, "Kriterij", Kriterij::getNaziv, 180);
        column(criteria, "Kategorija", k -> category(k.getKategorijaId()), 140);
        column(criteria, "Tip", k -> KonkursLabels.criterionType(k.getTipKriterija()), 85);
        column(criteria, "Izvor", k -> sourceNames.getOrDefault(k.getIzvorSifra(), k.getIzvorSifra()), 150);
        column(criteria, "Koef. / bodovi", k -> k.getTipKriterija() == TipKriterija.FORMULA
                ? KonkursLabels.number(k.getKoeficijent()) : KonkursLabels.number(k.getFiksniBodovi()), 100);
        column(criteria, "Max", k -> KonkursLabels.number(k.getMaxBodova()), 70);
        column(criteria, "Aktivan", k -> KonkursLabels.yesNo(k.isAktivan()), 75);
        column(scales, "Od", s -> KonkursLabels.number(s.odVrijednost()), 110);
        column(scales, "Do", s -> KonkursLabels.number(s.doVrijednost()), 110);
        column(scales, "Bodovi", s -> KonkursLabels.number(s.bodovi()), 110);
        column(requirements, "Dokument", r -> documentNames.getOrDefault(r.getTipDokumentaId(), "—"), 180);
        column(requirements, "Kategorija", r -> category(r.getKategorijaId()), 130);
        column(requirements, "Obavezan", r -> r.isUslovan() ? "Uslovno" : KonkursLabels.yesNo(r.isObavezan()), 100);
        column(requirements, "Odnosi se na", r -> KonkursLabels.appliesTo(r.getOdnosiSeNa()), 130);
        column(requirements, "Godine", r -> r.getGodinaOd() == null && r.getGodinaDo() == null ? "Sve"
                : (r.getGodinaOd() == null ? "1" : r.getGodinaOd()) + "–" + (r.getGodinaDo() == null ? "8" : r.getGodinaDo()), 80);
        column(requirements, "Ciklus", r -> KonkursLabels.cycle(r.getCiklusStudija()), 80);
        column(requirements, "Aktivan", r -> KonkursLabels.yesNo(r.isAktivan()), 75);
        column(requirements, "Napomena", RequiredDocument::getNapomena, 150);
        column(committee, "Ime i prezime", KomisijaClan::fullName, 190);
        column(committee, "Članstvo", m -> m.aktivan() ? "Aktivan" : "Uklonjen", 110);
        column(committee, "Imenovan", m -> DateTimes.formatDate(m.imenovanAt()), 115);
        for (TableView<?> table : List.of(competitions, categories, criteria, scales, requirements, committee)) {
            table.setEditable(false);
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        }
        statusFilter.getItems().add(new KonkursForms.Choice<>("Svi statusi", null));
        for (var status : StatusKonkursa.values()) {
            if (status != StatusKonkursa.NACRT)
                statusFilter.getItems().add(new KonkursForms.Choice<>(KonkursLabels.status(status), status));
        }
        statusFilter.getSelectionModel().selectFirst();
        search.textProperty().addListener((o, a, b) -> filter());
        statusFilter.valueProperty().addListener((o, a, b) -> filter());
        competitions.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (!updating) {
                if (b == null) clearDetail();
                else loadDetail(b.getId());
            }
        });
        criteria.getSelectionModel().selectedItemProperty().addListener((o, a, b) ->
                scales.getItems().setAll(current == null || b == null ? List.of() :
                        current.scales().stream().filter(s -> s.kriterijId() == b.getId()).toList()));
        refresh();
    }

    private static <T> void column(TableView<T> table, String title, Function<T, String> value, double width) {
        var column = new TableColumn<T, String>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                Objects.toString(value.apply(row.getValue()), "")));
        column.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                setText(empty ? null : text);
                setTooltip(empty || text == null || text.isBlank() ? null : new Tooltip(text));
            }
        });
        table.getColumns().add(column);
    }

    private String category(Long id) {
        return id == null ? "Cijeli konkurs" : categoryNames.getOrDefault(id, "—");
    }

    @FXML private void refresh() {
        if (screen.isDisable()) return;
        var selected = competitions.getSelectionModel().getSelectedItem();
        Long keep = selected == null ? null : selected.getId();
        updating = true;
        competitions.getItems().clear();
        updating = false;
        all = List.of();
        count.setText("—");
        clearDetail();
        AccountTask.run(screen, statusMessage, () -> service.list(actor), loaded -> {
            all = loaded;
            filter();
            if (keep != null) competitions.getItems().stream().filter(k -> keep.equals(k.getId()))
                    .findFirst().ifPresent(k -> competitions.getSelectionModel().select(k));
        });
    }

    private void filter() {
        if (updating) return;
        var selected = competitions.getSelectionModel().getSelectedItem();
        Long before = selected == null ? null : selected.getId();
        var option = statusFilter.getValue();
        var predicate = new KonkursFilter(search.getText(), option == null ? null : option.value(), null);
        updating = true;
        try {
            competitions.getSelectionModel().clearSelection();
            competitions.setItems(FXCollections.observableArrayList(all.stream().filter(predicate).toList()));
            competitions.sort();
            count.setText(competitions.getItems().size() + " konkursa");
            if (before != null) competitions.getItems().stream().filter(k -> before.equals(k.getId()))
                    .findFirst().ifPresent(k -> competitions.getSelectionModel().select(k));
        } finally { updating = false; }
        if (competitions.getSelectionModel().getSelectedItem() == null) clearDetail();
    }

    private void loadDetail(long id) {
        clearDetail();
        if (!Session.isCurrent(actor)) return;
        AccountTask.run(screen, statusMessage, () -> service.details(actor, id), this::showDetail);
    }

    private void clearDetail() {
        current = null;
        detail.setVisible(false);
        detail.setManaged(false);
        categories.getItems().clear();
        criteria.getItems().clear();
        scales.getItems().clear();
        requirements.getItems().clear();
        committee.getItems().clear();
    }

    private void showDetail(CommitteeCompetitionService.Details loaded) {
        current = loaded;
        var k = loaded.competition();
        detailTitle.setText(k.getNaziv() + " (" + k.getAkademskaGodina() + ")");
        summary.setText(KonkursLabels.status(k.getStatus()) + " · Prijave: "
                + DateTimes.formatDate(k.getDatumOd()) + " – " + DateTimes.formatDate(k.getDatumDo())
                + " · Budžet: " + KonkursLabels.number(k.getUkupanBudzet()) + " KM · Stipendija: "
                + k.getBrojStipendija() + " · Rok dopune: " + DateTimes.formatDateTime(k.getRokDopune())
                + " · Rok žalbi: " + DateTimes.formatDateTime(k.getRokZalbi()));
        description.setText(Objects.toString(k.getOpis(), ""));
        permission.setText(CommitteeWorkPolicy.canWrite(k.getStatus())
                ? "Postavke konkursa su samo za čitanje. Bodujte svoje aktivne dodjele u listi prijava."
                : "Samo čitanje. Bodovanje nije dostupno dok konkurs nije zatvoren.");
        categoryNames.clear();
        loaded.categories().forEach(c -> categoryNames.put(c.getId(), c.getNaziv()));
        sourceNames.clear();
        loaded.sources().forEach(s -> sourceNames.put(s.sifra(), s.naziv()));
        documentNames.clear();
        loaded.types().forEach(t -> documentNames.put(t.id(), t.naziv()));
        categories.getItems().setAll(loaded.categories());
        criteria.getItems().setAll(loaded.criteria());
        requirements.getItems().setAll(loaded.requirements());
        committee.getItems().setAll(loaded.committee());
        detail.setVisible(true);
        detail.setManaged(true);
    }

    @FXML private void clearFilters() {
        updating = true;
        search.clear();
        statusFilter.getSelectionModel().selectFirst();
        updating = false;
        filter();
    }
}
