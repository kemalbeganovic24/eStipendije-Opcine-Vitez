package org.example.controller;

import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.HouseholdMember.MemberStatus;
import org.example.model.HouseholdMember.Relation;
import org.example.model.RequiredDocument;
import org.example.service.ApplicationDraft;
import org.example.service.PdfValidation;
import org.example.util.DateTimes;

import java.io.File;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.example.service.PdfValidation.sizeLabel;

final class DraftAttachments {
    private record Selection(Path path, long size) {}

    private final VBox pane;
    private final Node screen;
    private final Label status;
    private final Map<Slot, Selection> uploads = new HashMap<>();
    private final Set<Slot> removals = new HashSet<>();
    private final Set<Slot> mandatory = new HashSet<>();
    private final Set<Slot> attached = new HashSet<>();
    private final Label progress = label("", "field-label");
    private ApplicationDraft draft;

    DraftAttachments(VBox pane, Node screen, Label status) {
        this.pane = pane;
        this.screen = screen;
        this.status = status;
    }

    void reset(ApplicationDraft draft) {
        this.draft = draft;
        uploads.clear();
        removals.clear();
    }

    Map<Slot, Path> uploads() {
        Map<Slot, Path> paths = new HashMap<>();
        uploads.forEach((slot, selection) -> paths.put(slot, selection.path()));
        return Map.copyOf(paths);
    }

    Set<Slot> removals() {
        return Set.copyOf(removals);
    }

    void display(long categoryId, ApplicationDraft.Studies studies, List<HouseholdMember> members) {
        pane.getChildren().clear();
        mandatory.clear();
        attached.clear();
        var applicable = draft.applicable(categoryId, studies, members);
        Map<Slot, RequiredDocument> rows = new LinkedHashMap<>(applicable);
        // Prilozi iz ranijeg izbora ostaju vidljivi dok student izričito ne odluči šta s njima.
        draft.documents().keySet().forEach(slot -> rows.putIfAbsent(slot.first(), null));
        uploads.keySet().forEach(slot -> rows.putIfAbsent(slot.first(), null));
        if (rows.isEmpty()) {
            pane.getChildren().add(new Label("Za odabrane podatke nema traženih dokumenata."));
            return;
        }
        progress.setText("");
        pane.getChildren().add(progress);
        Map<Long, HouseholdMember> people = new HashMap<>();
        members.forEach(member -> people.put(member.key(), member));
        var siblings = members.stream().filter(m -> m.relation() == Relation.BRAT || m.relation() == Relation.SESTRA)
                .filter(m -> m.status() == MemberStatus.STUDENT_UCENIK).map(HouseholdMember::name).toList();
        var firstAdditional = applicable.keySet().stream().filter(s -> s.requirementId() < 0).findFirst();
        rows.forEach((slot, requirement) -> {
            if (firstAdditional.filter(slot::equals).isPresent()) {
                pane.getChildren().add(label("Dodatni prilozi nacrta", "section-title"));
                pane.getChildren().add(label("Oznake obaveznosti prate prijavni obrazac. Ovi prilozi se čuvaju "
                        + "odvojeno od službenih zahtjeva konkursa.", "secondary"));
            }
            VBox card = new VBox(8);
            card.getStyleClass().add("card");
            if (requirement == null) {
                card.getChildren().add(label("Prilog više ne odgovara prijavi. Uklonite ga ili vratite prethodne podatke.", "error"));
            } else {
                var type = draft.typeFor(slot, requirement);
                var member = people.get(slot.memberKey());
                String person = member == null ? "Student" : member.name();
                boolean incomeProof = slot.incomeType() != null || member != null && !member.incomes().isEmpty()
                        && ("DOKAZ_PRIMANJA".equals(type.sifra())
                        || member.incomes().getFirst().type().proof().sifra().equals(type.sifra()));
                boolean schoolProof = requirement.isUslovan() && "POTVRDA_SKOL".equals(type.sifra())
                        && !siblings.isEmpty() && member == null;
                boolean required = requirement.isObavezan() || schoolProof || incomeProof;
                if (required) mandatory.add(slot);
                Label badge = label(required ? "Obavezno" : requirement.isUslovan() ? "Uslovno" : "Opcionalno", "badge");
                if (required) badge.getStyleClass().add("required");
                badge.setMinWidth(Label.USE_PREF_SIZE);
                Label title = label(incomeProof ? member.incomes().getFirst().type().proof().naziv() + " – " + person
                        : type.naziv(), "section-title");
                title.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(title, Priority.ALWAYS);
                HBox heading = new HBox(10, title, badge);
                heading.setAlignment(Pos.CENTER_LEFT);
                card.getChildren().addAll(heading, label(person + "  ·  PDF do "
                        + sizeLabel(requirement.pdfLimitBytes()) + " po datoteci", "secondary"));
                if (schoolProof) {
                    card.getChildren().add(label("Prema podacima iz koraka „Porodica” priložite potvrdu za: "
                            + String.join(", ", siblings) + ".", "field-label"));
                }
                if (incomeProof) {
                    card.getChildren().add(label("Mjesečni iznos: "
                            + member.incomes().getFirst().amount().toPlainString().replace('.', ',') + " KM", "field-label"));
                } else if (member != null && "DOKAZ_PRIMANJA".equals(type.sifra())) {
                    String proof = switch (member.status()) {
                        case ZAPOSLEN -> "Potvrda o prosječnoj plati za posljednja tri mjeseca.";
                        case PENZIONER -> "Penzioni ček ili drugi dokaz o visini penzije.";
                        case NEZAPOSLEN -> "Potvrda s biroa ili potvrda MIO/PIO za ostale nezaposlene punoljetne članove.";
                        default -> null;
                    };
                    if (proof != null) card.getChildren().add(label(proof, "field-label"));
                }
                if (requirement.getNapomena() != null) {
                    card.getChildren().add(label(requirement.getNapomena(), requirement.isUslovan() ? "field-label" : "secondary"));
                }
            }
            VBox files = new VBox(8);
            card.getChildren().add(files);
            pane.getChildren().add(card);
            showFiles(files, slot, requirement);
        });
    }

    private void showFiles(VBox files, Slot first, RequiredDocument requirement) {
        var slots = new TreeSet<Slot>(Comparator.comparingInt(Slot::number));
        draft.documents().keySet().stream().filter(s -> s.first().equals(first)).forEach(slots::add);
        uploads.keySet().stream().filter(s -> s.first().equals(first)).forEach(slots::add);
        files.getChildren().clear();
        if (slots.isEmpty() && requirement == null) {
            pane.getChildren().remove(files.getParent());
            return;
        }
        for (Slot slot : slots) {
            files.getChildren().add(fileRow(files, slot, requirement));
        }
        if (requirement != null) {
            boolean hasFile = slots.stream().anyMatch(slot -> uploads.containsKey(slot)
                    || !removals.contains(slot) && draft.documents().get(slot).integrity() != DraftDocument.Integrity.MISMATCH
                    && draft.documents().get(slot).integrity() != DraftDocument.Integrity.UNAVAILABLE);
            if (hasFile) attached.add(first);
            else attached.remove(first);
            long count = mandatory.stream().filter(attached::contains).count();
            progress.setText("Obavezni prilozi s PDF-om: " + count + " od " + mandatory.size());
            Button add = new Button(slots.isEmpty() ? "Dodaj PDF" : "Dodaj još PDF-ova");
            if (!hasFile) add.getStyleClass().add("primary");
            add.setAccessibleText(add.getText() + " – " + draft.typeFor(first, requirement).naziv());
            add.setOnAction(event -> {
                var selected = chooser().showOpenMultipleDialog(pane.getScene().getWindow());
                if (selected != null && !selected.isEmpty()) {
                    Map<Slot, Path> candidates = new LinkedHashMap<>();
                    int number = 1;
                    for (File file : selected) {
                        Slot slot;
                        do {
                            slot = new Slot(first.requirementId(), first.memberKey(), number++, first.incomeType());
                        } while (slots.contains(slot));
                        candidates.put(slot, file.toPath());
                    }
                    validateSelection(files, first, requirement, candidates);
                }
            });
            Label state = label(hasFile ? "PDF priložen" : mandatory.contains(first) ? "Nedostaje PDF" : "Bez priloga",
                    hasFile ? "badge" : "secondary");
            if (hasFile) state.getStyleClass().add("active");
            HBox controls = new HBox(10, add, state);
            controls.setAlignment(Pos.CENTER_LEFT);
            files.getChildren().add(controls);
        }
    }

    private void validateSelection(VBox files, Slot first, RequiredDocument requirement, Map<Slot, Path> candidates) {
        long limit = requirement.pdfLimitBytes();
        Task<Map<Slot, Selection>> task = new Task<>() {
            @Override
            protected Map<Slot, Selection> call() {
                Map<Slot, Selection> checked = new HashMap<>();
                candidates.forEach((slot, path) ->
                        checked.put(slot, new Selection(path, PdfValidation.validate(path, limit))));
                return checked;
            }
        };
        // Odabir mijenja nacrt tek kada sve datoteke prođu provjeru.
        task.setOnSucceeded(event -> {
            uploads.putAll(task.getValue());
            showFiles(files, first, requirement);
            AccountTask.message(status, "", false);
            screen.setDisable(false);
        });
        task.setOnFailed(event -> {
            Throwable error = task.getException();
            String reason = error instanceof IllegalArgumentException ? error.getMessage()
                    : "Provjerite možete li otvoriti odabrani PDF.";
            AccountTask.message(status, "Odabir nije prihvaćen. " + reason, true);
            screen.setDisable(false);
        });
        screen.setDisable(true);
        AccountTask.message(status, "Provjeravam PDF dokumente…", false);
        Thread.ofPlatform().daemon().name("pdf-validation").start(task);
    }

    private Node fileRow(VBox files, Slot slot, RequiredDocument requirement) {
        DraftDocument saved = draft.documents().get(slot);
        Selection selected = uploads.get(slot);
        boolean removing = removals.contains(slot);
        String name = selected != null ? selected.path().getFileName().toString() : saved.name();
        VBox details = new VBox(3, label(name, "field-label"));
        details.setMinWidth(0);
        HBox.setHgrow(details, Priority.ALWAYS);
        if (selected != null || removing) {
            details.getChildren().add(label(removing ? "Za uklanjanje"
                    : sizeLabel(selected.size()) + "  ·  Odabrano, još nije sačuvano", "secondary"));
            if (selected != null && saved != null) {
                details.getChildren().add(label("Nakon spremanja verzija " + saved.version()
                        + " („" + saved.name() + "”) ostaje u historiji.", "secondary"));
            }
        } else {
            String metadata = sizeLabel(saved.sizeBytes()) + "  ·  Verzija " + saved.version();
            details.getChildren().add(label(metadata, "secondary"));
            switch (saved.integrity()) {
                case VERIFIED -> details.getChildren().add(label("Sadržaj PDF-a provjeren", "secondary"));
                case MISMATCH -> details.getChildren().add(label("Sadržaj kopije je izmijenjen. Zamijenite PDF.", "error"));
                case UNAVAILABLE -> details.getChildren().add(label("Kopija nije dostupna. Provjerite spremište ili zamijenite PDF.", "error"));
                case UNCHECKED -> { }
            }
        }
        HBox actions = new HBox(8, details);
        actions.setAlignment(Pos.CENTER_LEFT);
        if (requirement != null && !removing) {
            Button choose = new Button("Zamijeni PDF");
            choose.setOnAction(event -> {
                File file = chooser().showOpenDialog(pane.getScene().getWindow());
                if (file != null) {
                    validateSelection(files, slot.first(), requirement, Map.of(slot, file.toPath()));
                }
            });
            actions.getChildren().add(choose);
        }
        Button remove = new Button(removing ? "Vrati" : selected != null && saved != null ? "Poništi" : "Ukloni");
        remove.setOnAction(event -> {
            if (selected != null) {
                uploads.remove(slot);
            } else if (removing) {
                removals.remove(slot);
            } else {
                removals.add(slot);
            }
            AccountTask.message(status, "", false);
            showFiles(files, slot.first(), requirement);
        });
        actions.getChildren().add(remove);
        if (saved == null || saved.history().isEmpty() || removing) {
            return actions;
        }
        VBox versions = new VBox(6);
        for (var previous : saved.history()) {
            versions.getChildren().add(label("Verzija " + previous.version() + "  ·  " + previous.name()
                    + "  ·  " + sizeLabel(previous.sizeBytes()) + "  ·  "
                    + DateTimes.formatDateTime(previous.createdAt()), "secondary"));
        }
        TitledPane history = new TitledPane("Ranije verzije (" + saved.history().size() + ")", versions);
        history.setExpanded(false);
        return new VBox(4, actions, history);
    }

    private static FileChooser chooser() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Odaberite PDF");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokumenti", "*.pdf", "*.PDF"));
        return chooser;
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add(style);
        return label;
    }
}
