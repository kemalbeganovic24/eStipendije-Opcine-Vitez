package org.example.controller;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.example.model.CiklusStudija;
import org.example.model.DokumentObrasca;
import org.example.model.IzvorBodovanja;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Kriterij;
import org.example.model.OdnosiSeNa;
import org.example.model.PredlozakKategorije;
import org.example.model.RequiredDocument;
import org.example.model.TipDokumenta;
import org.example.model.TipKriterija;
import org.example.service.KonkursInputs;
import org.example.util.DateTimes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** Forme za unos podataka konkursa. Svaka forma vraća čvor za prikaz i čitač unosa. */
final class KonkursForms {

    record Form<I>(Node node, Supplier<I> reader) {
    }

    /** Stavka u padajućoj listi: tekst za prikaz i vrijednost. */
    record Choice<T>(String label, T value) {
        @Override
        public String toString() {
            return label;
        }
    }

    private KonkursForms() {
    }

    // ------------------------------------------------------------------ pomoćno

    static VBox field(String label, Node control) {
        Label caption = new Label(label);
        caption.getStyleClass().add("field-label");
        VBox box = new VBox(4, caption, control);
        box.setFillWidth(true);
        return box;
    }

    private static TextField text(String value, String prompt) {
        TextField field = new TextField(value == null ? "" : value);
        field.setPromptText(prompt);
        return field;
    }

    private static <T> ComboBox<Choice<T>> combo(List<Choice<T>> items, T selected) {
        ComboBox<Choice<T>> box = new ComboBox<>();
        box.getItems().setAll(items);
        box.setMaxWidth(Double.MAX_VALUE);
        for (Choice<T> item : items) {
            if (Objects.equals(item.value(), selected)) {
                box.setValue(item);
                break;
            }
        }
        if (box.getValue() == null && !items.isEmpty()) {
            box.setValue(items.get(0));
        }
        return box;
    }

    private static <T> T value(ComboBox<Choice<T>> box) {
        return box.getValue() == null ? null : box.getValue().value();
    }

    private static List<Choice<Long>> categoryChoices(List<Kategorija> categories) {
        List<Choice<Long>> items = new ArrayList<>();
        items.add(new Choice<>("Cijeli konkurs (sve kategorije)", null));
        for (Kategorija category : categories) {
            items.add(new Choice<>(category.getNaziv(), category.getId()));
        }
        return items;
    }

    static String text(String value) {
        return value == null ? "" : value;
    }

    // ------------------------------------------------------------------ konkurs

    static Form<KonkursInputs.Competition> competition(Konkurs existing) {
        TextField name = text(existing == null ? "" : existing.getNaziv(), "npr. Konkurs za stipendije 2026/2027");
        TextField year = text(existing == null ? "" : existing.getAkademskaGodina(), "2026/2027");
        TextArea description = new TextArea(existing == null ? "" : text(existing.getOpis()));
        description.setPrefRowCount(3);
        description.setWrapText(true);
        TextField budget = text(existing == null ? "" : KonkursLabels.number(existing.getUkupanBudzet()), "KM");
        TextField count = text(existing == null ? "" : String.valueOf(existing.getBrojStipendija()), "20");
        DatePicker from = new DatePicker(existing == null ? null : DateTimes.toLocalDate(existing.getDatumOd()));
        DatePicker to = new DatePicker(existing == null ? null : DateTimes.toLocalDate(existing.getDatumDo()));
        DatePicker supplement = new DatePicker(existing == null ? null : DateTimes.toLocalDate(existing.getRokDopune()));
        DatePicker appeals = new DatePicker(existing == null ? null : DateTimes.toLocalDate(existing.getRokZalbi()));
        for (DatePicker picker : List.of(from, to, supplement, appeals)) {
            picker.setMaxWidth(Double.MAX_VALUE);
        }

        VBox box = new VBox(10,
                field("Naziv konkursa", name),
                field("Akademska godina", year),
                field("Opis (nije obavezan)", description),
                field("Ukupni budžet (KM)", budget),
                field("Ukupan broj stipendija", count),
                field("Početak prijava", from),
                field("Kraj prijava", to),
                field("Rok za dopunu dokumenata (nije obavezan)", supplement),
                field("Rok za žalbe (nije obavezan)", appeals));
        return new Form<>(box, () -> new KonkursInputs.Competition(name.getText(), year.getText(),
                description.getText(), budget.getText(), count.getText(), from.getValue(), to.getValue(),
                supplement.getValue(), appeals.getValue()));
    }

    // ------------------------------------------------------------------ kategorija

    static Form<List<KonkursInputs.Category>> categoryTemplates(List<Kategorija> existing, long remaining) {
        Label help = new Label("Unesite kvote za kategorije koje želite dodati. Prazna polja se preskaču.");
        help.setWrapText(true);
        Label available = new Label();
        available.setId("templateQuota");
        available.setWrapText(true);
        available.getStyleClass().add("field-label");
        VBox box = new VBox(9, help, available);
        var quotas = new EnumMap<PredlozakKategorije, TextField>(PredlozakKategorije.class);
        String group = "";
        for (var template : PredlozakKategorije.values()) {
            if (!group.equals(template.grupa())) {
                group = template.grupa();
                Label heading = new Label(group);
                heading.getStyleClass().add("section-title");
                box.getChildren().add(heading);
            }
            Label name = new Label(template.naziv());
            name.setWrapText(true);
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            HBox row = new HBox(8, name);
            row.setAlignment(Pos.CENTER_LEFT);
            if (template.postojiU(existing)) {
                Label added = new Label("Već dodana");
                added.getStyleClass().add("secondary");
                row.getChildren().add(added);
            } else {
                TextField quota = text("", "Kvota");
                quota.setId("quota" + template.name());
                quota.setAccessibleText("Kvota za " + template.naziv());
                quota.setPrefWidth(84);
                quota.setMinWidth(84);
                quotas.put(template, quota);
                row.getChildren().add(quota);
            }
            box.getChildren().add(row);
        }
        Supplier<List<KonkursInputs.Category>> read = () -> quotas.entrySet().stream()
                .filter(entry -> !entry.getValue().getText().isBlank())
                .map(entry -> new KonkursInputs.Category(entry.getKey().naziv(), entry.getKey().opis(),
                        entry.getValue().getText(), null, true))
                .toList();
        Runnable updateQuota = () -> {
            try {
                long total = read.get().stream().mapToLong(KonkursInputs.Category::parsedQuota).sum();
                String summary = "Zbir novih kvota: " + total + "   ·   Dostupno: " + remaining;
                if (total > remaining) {
                    summary += "   ·   Prekoračenje: " + (total - remaining);
                }
                AccountTask.message(available, summary, total > remaining);
            } catch (IllegalArgumentException error) {
                AccountTask.message(available, error.getMessage(), true);
            }
        };
        quotas.values().forEach(field -> field.textProperty().addListener(obs -> updateQuota.run()));
        updateQuota.run();
        return new Form<>(box, read);
    }

    static Form<KonkursInputs.Category> category(Kategorija existing) {
        TextField name = text(existing == null ? "" : existing.getNaziv(), "npr. Srednja škola ili Fakultet");
        TextArea description = new TextArea(existing == null ? "" : text(existing.getOpis()));
        description.setPrefRowCount(2);
        description.setWrapText(true);
        TextField quota = text(existing == null ? "" : String.valueOf(existing.getKvotaStipendija()), "broj stipendija");
        TextField minAverage = text(existing == null ? "" : KonkursLabels.number(existing.getMinProsjek()),
                "npr. 8.00 (nije obavezno)");
        CheckBox active = new CheckBox("Aktivna");
        active.setSelected(existing == null || existing.isAktivna());

        VBox box = new VBox(10, field("Naziv", name), field("Opis (nije obavezan)", description),
                field("Kvota stipendija", quota), field("Minimalni prosjek", minAverage), active);
        return new Form<>(box, () -> new KonkursInputs.Category(name.getText(), description.getText(),
                quota.getText(), minAverage.getText(), active.isSelected()));
    }

    // ------------------------------------------------------------------ kriterij

    static Form<KonkursInputs.Criterion> criterion(Kriterij existing, List<Kategorija> categories,
                                                   List<IzvorBodovanja> sources) {
        ComboBox<Choice<Long>> category = combo(categoryChoices(categories),
                existing == null ? null : existing.getKategorijaId());
        TextField name = text(existing == null ? "" : existing.getNaziv(), "npr. Prosjek ocjena");
        TextArea description = new TextArea(existing == null ? "" : text(existing.getOpis()));
        description.setPrefRowCount(2);
        description.setWrapText(true);

        List<Choice<TipKriterija>> types = List.of(
                new Choice<>("Formula (bodovi = vrijednost × koeficijent)", TipKriterija.FORMULA),
                new Choice<>("Skala (bodovi po intervalima vrijednosti)", TipKriterija.SKALA),
                new Choice<>("Da/Ne (fiksni bodovi ako je uslov ispunjen)", TipKriterija.DA_NE));
        ComboBox<Choice<TipKriterija>> type = combo(types, existing == null ? TipKriterija.FORMULA
                : existing.getTipKriterija());

        ComboBox<Choice<String>> source = new ComboBox<>();
        source.setMaxWidth(Double.MAX_VALUE);
        TextField coefficient = text(existing == null ? "" : KonkursLabels.number(existing.getKoeficijent()),
                "npr. 5");
        TextField fixed = text(existing == null ? "" : KonkursLabels.number(existing.getFiksniBodovi()), "bodovi");
        TextField max = text(existing == null ? "" : KonkursLabels.number(existing.getMaxBodova()), "npr. 50");
        CheckBox active = new CheckBox("Aktivan");
        active.setSelected(existing == null || existing.isAktivan());

        VBox coefficientBox = field("Koeficijent", coefficient);
        VBox fixedBox = field("Bodovi za „Da”", fixed);

        Runnable refresh = () -> {
            TipKriterija selected = value(type);
            String wanted = selected == TipKriterija.DA_NE ? "BOOL" : "BROJ";
            String previous = value(source);
            List<Choice<String>> items = new ArrayList<>();
            for (IzvorBodovanja item : sources) {
                if (wanted.equals(item.tipVrijednosti())) {
                    items.add(new Choice<>(item.naziv(), item.sifra()));
                }
            }
            source.getItems().setAll(items);
            Choice<String> keep = null;
            String preferred = previous != null ? previous : existing == null ? null : existing.getIzvorSifra();
            for (Choice<String> item : items) {
                if (item.value().equals(preferred)) {
                    keep = item;
                }
            }
            source.setValue(keep);
            coefficientBox.setVisible(selected == TipKriterija.FORMULA);
            coefficientBox.setManaged(selected == TipKriterija.FORMULA);
            fixedBox.setVisible(selected == TipKriterija.DA_NE);
            fixedBox.setManaged(selected == TipKriterija.DA_NE);
        };
        type.valueProperty().addListener((observable, before, after) -> refresh.run());
        refresh.run();

        VBox box = new VBox(10, field("Kategorija", category), field("Naziv kriterija", name),
                field("Opis (nije obavezan)", description), field("Tip kriterija", type),
                field("Izvor podatka", source), coefficientBox, fixedBox,
                field("Maksimalni bodovi", max), active);
        return new Form<>(box, () -> new KonkursInputs.Criterion(value(category), name.getText(),
                description.getText(), value(type), value(source), coefficient.getText(), fixed.getText(),
                max.getText(), active.isSelected()));
    }

    // ------------------------------------------------------------------ zahtijevani dokument

    record DocumentTemplate(long categoryId, PredlozakKategorije template) {}

    static Form<DocumentTemplate> documentTemplate(List<Kategorija> categories, Long selectedId) {
        var category = combo(categories.stream().map(c -> new Choice<>(c.getNaziv(), c)).toList(), null);
        category.setPromptText("Odaberite kategoriju");
        if (categories.size() > 1) {
            category.setValue(null);
        }
        var template = new ComboBox<Choice<PredlozakKategorije>>();
        template.setMaxWidth(Double.MAX_VALUE);
        template.setPromptText("Odaberite obrazac");
        for (var item : PredlozakKategorije.values()) {
            template.getItems().add(new Choice<>(item.naziv(), item));
        }
        VBox preview = new VBox(6);
        template.valueProperty().addListener((obs, before, after) -> {
            preview.getChildren().clear();
            if (after == null) return;
            var docs = DokumentObrasca.zaKategoriju(after.value());
            for (boolean mandatory : List.of(true, false)) {
                var group = docs.stream().filter(d -> d.obavezan() == mandatory).toList();
                if (group.isEmpty()) continue;
                Label title = new Label((mandatory ? "Obavezni" : "Uslovni") + " (" + group.size() + ")");
                title.getStyleClass().add("section-title");
                preview.getChildren().add(title);
                for (var doc : group) {
                    Label label = new Label("• " + doc.naziv());
                    label.setWrapText(true);
                    preview.getChildren().add(label);
                }
            }
        });
        Runnable match = () -> {
            var selected = value(category);
            template.setValue(template.getItems().stream()
                    .filter(t -> selected != null && t.value().postojiU(List.of(selected)))
                    .findFirst().orElse(null));
            template.setDisable(selected == null || template.getValue() != null);
        };
        category.valueProperty().addListener((obs, old, next) -> match.run());
        category.getItems().stream().filter(c -> c.value().getId().equals(selectedId))
                .findFirst().ifPresent(category::setValue);
        match.run();
        Label hint = new Label("Dodaju se samo novi zahtjevi. Već podešeni tipovi za kategoriju ili cijeli konkurs ostaju nepromijenjeni, uključujući neaktivne.");
        hint.setWrapText(true);
        hint.getStyleClass().add("secondary");
        VBox form = new VBox(10, field("Kategorija konkursa", category), field("Prijavni obrazac", template),
                hint, preview);
        return new Form<>(form, () -> {
            if (value(category) == null || value(template) == null) {
                throw new IllegalArgumentException("Odaberite kategoriju i prijavni obrazac.");
            }
            return new DocumentTemplate(value(category).getId(), value(template));
        });
    }

    static Form<KonkursInputs.Requirement> requirement(RequiredDocument existing, List<Kategorija> categories,
                                                       List<TipDokumenta> documentTypes, Long defaultCategory) {
        ComboBox<Choice<Long>> category = combo(categoryChoices(categories),
                existing == null ? defaultCategory : existing.getKategorijaId());
        List<Choice<Integer>> typeItems = new ArrayList<>();
        for (TipDokumenta type : documentTypes) {
            typeItems.add(new Choice<>(type.naziv(), type.id()));
        }
        ComboBox<Choice<Integer>> type = combo(typeItems, existing == null ? null : existing.getTipDokumentaId());

        List<Choice<OdnosiSeNa>> targets = new ArrayList<>();
        for (OdnosiSeNa target : OdnosiSeNa.values()) {
            targets.add(new Choice<>(KonkursLabels.appliesTo(target), target));
        }
        ComboBox<Choice<OdnosiSeNa>> appliesTo = combo(targets, existing == null ? OdnosiSeNa.STUDENT
                : existing.getOdnosiSeNa());

        List<Choice<CiklusStudija>> cycles = new ArrayList<>();
        cycles.add(new Choice<>("Svi ciklusi", null));
        for (CiklusStudija cycle : CiklusStudija.values()) {
            cycles.add(new Choice<>(KonkursLabels.cycle(cycle), cycle));
        }
        ComboBox<Choice<CiklusStudija>> cycle = combo(cycles, existing == null ? null : existing.getCiklusStudija());

        ComboBox<String> obligation = new ComboBox<>();
        obligation.getItems().addAll("Obavezno", "Uslovno", "Opcionalno");
        obligation.setMaxWidth(Double.MAX_VALUE);
        obligation.setValue(existing == null || existing.isObavezan() ? "Obavezno"
                : existing.isUslovan() ? "Uslovno" : "Opcionalno");
        TextField yearFrom = text(existing == null || existing.getGodinaOd() == null ? ""
                : String.valueOf(existing.getGodinaOd()), "od (1–8)");
        TextField yearTo = text(existing == null || existing.getGodinaDo() == null ? ""
                : String.valueOf(existing.getGodinaDo()), "do (1–8)");
        String sizeText = "";
        if (existing != null && existing.getMaksimalnoBajta() != null) {
            sizeText = java.math.BigDecimal.valueOf(existing.pdfLimitBytes())
                    .divide(java.math.BigDecimal.valueOf(1024L * 1024L), 1, java.math.RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
        }
        TextField maxMb = text(sizeText, "Do " + RequiredDocument.MAX_PDF_MB + " MB");
        TextField note = text(existing == null ? "" : text(existing.getNapomena()).replaceFirst("^Uslovno:\\s*", ""),
                "Za uslovni dokument navedite kada se prilaže");
        CheckBox active = new CheckBox("Aktivan");
        active.setSelected(existing == null || existing.isAktivan());

        VBox box = new VBox(10, field("Kategorija", category), field("Tip dokumenta", type),
                field("Odnosi se na", appliesTo), field("Ciklus studija", cycle), field("Obaveznost", obligation),
                field("Godina studija od", yearFrom), field("Godina studija do", yearTo),
                field("Najveća veličina (MB)", maxMb), field("Napomena", note), active);
        return new Form<>(box, () -> {
            String explanation = note.getText().strip();
            if ("Uslovno".equals(obligation.getValue())) {
                if (explanation.isEmpty()) {
                    throw new IllegalArgumentException("U napomeni navedite kada je dokument obavezan.");
                }
                explanation = "Uslovno: " + explanation;
            }
            return new KonkursInputs.Requirement(value(category), value(type),
                    "Obavezno".equals(obligation.getValue()), yearFrom.getText(), yearTo.getText(), value(cycle),
                    maxMb.getText(), value(appliesTo), explanation, active.isSelected());
        });
    }

    // ------------------------------------------------------------------ interval skale

    record Band(String from, String to, String points) {
    }

    static Form<Band> scaleBand() {
        TextField from = text("", "npr. 8.00");
        TextField to = text("", "npr. 8.99");
        TextField points = text("", "bodovi za ovaj interval");
        VBox box = new VBox(10, field("Vrijednost od (uključivo)", from), field("Vrijednost do (uključivo)", to),
                field("Bodovi", points));
        return new Form<>(box, () -> new Band(from.getText(), to.getText(), points.getText()));
    }
}
