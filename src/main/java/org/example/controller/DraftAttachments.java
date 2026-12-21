package org.example.controller;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.RequiredDocument;
import org.example.service.ApplicationDraft;
import org.example.service.DraftRules;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

final class DraftAttachments {
    private final VBox pane;
    private final Map<Slot, Path> uploads = new HashMap<>();
    private final Set<Slot> removals = new HashSet<>();
    private final Runnable changed;
    private ApplicationDraft draft;

    DraftAttachments(VBox pane, Runnable changed) {
        this.pane = pane;
        this.changed = changed;
    }

    void reset(ApplicationDraft draft) {
        this.draft = draft;
        uploads.clear();
        removals.clear();
    }

    Map<Slot, Path> uploads() {
        return Map.copyOf(uploads);
    }

    Set<Slot> removals() {
        return Set.copyOf(removals);
    }

    void display(long categoryId, ApplicationDraft.Studies studies, List<HouseholdMember> members) {
        pane.getChildren().clear();
        var applicable = DraftRules.applicable(draft.requirements(), categoryId, studies, members);
        Map<Slot, RequiredDocument> rows = new LinkedHashMap<>(applicable);
        // Prilozi iz ranijeg izbora ostaju vidljivi dok student izričito ne odluči šta s njima.
        draft.documents().keySet().forEach(slot -> rows.putIfAbsent(slot.first(), null));
        uploads.keySet().forEach(slot -> rows.putIfAbsent(slot.first(), null));
        if (rows.isEmpty()) {
            pane.getChildren().add(new Label("Za odabrane podatke nema traženih dokumenata."));
        }
        Map<Long, String> names = new HashMap<>();
        members.forEach(member -> names.put(member.key(), member.name()));
        rows.forEach((slot, requirement) -> {
            VBox card = new VBox(8);
            card.getStyleClass().add("card");
            if (requirement == null) {
                card.getChildren().add(label("Prilog više ne odgovara prijavi. Uklonite ga ili vratite prethodne podatke.", "error"));
            } else {
                String title = draft.documentTypes().get(requirement.getTipDokumentaId());
                String person = slot.memberKey() == null ? "Student" : names.get(slot.memberKey());
                String size = "  ·  do " + sizeLabel(requirement.pdfLimitBytes()) + " po PDF-u";
                card.getChildren().addAll(label(title, "section-title"), label(person + "  ·  "
                        + (requirement.isObavezan() ? "Obavezno" : "Opcionalno") + size, "secondary"));
                if (requirement.getNapomena() != null) {
                    card.getChildren().add(label(requirement.getNapomena(), "secondary"));
                }
            }
            VBox files = new VBox(8);
            card.getChildren().add(files);
            pane.getChildren().add(card);
            showFiles(files, slot, requirement != null);
        });
    }

    private void showFiles(VBox files, Slot first, boolean applicable) {
        var slots = new TreeSet<Slot>(Comparator.comparingInt(Slot::number));
        draft.documents().keySet().stream().filter(s -> s.first().equals(first)).forEach(slots::add);
        uploads.keySet().stream().filter(s -> s.first().equals(first)).forEach(slots::add);
        files.getChildren().clear();
        if (slots.isEmpty() && !applicable) {
            pane.getChildren().remove(files.getParent());
            return;
        }
        for (Slot slot : slots) {
            files.getChildren().add(fileRow(files, slot, applicable));
        }
        if (applicable) {
            Button add = new Button(slots.isEmpty() ? "Dodaj PDF" : "Dodaj još PDF-ova");
            add.setOnAction(event -> {
                var selected = chooser().showOpenMultipleDialog(pane.getScene().getWindow());
                if (selected != null && !selected.isEmpty()) {
                    int number = 1;
                    for (File file : selected) {
                        Slot slot;
                        do {
                            slot = new Slot(first.requirementId(), first.memberKey(), number++);
                        } while (slots.contains(slot));
                        uploads.put(slot, file.toPath());
                    }
                    changed.run();
                    showFiles(files, first, true);
                }
            });
            files.getChildren().add(add);
        }
    }

    private HBox fileRow(VBox files, Slot slot, boolean applicable) {
        DraftDocument saved = draft.documents().get(slot);
        Path selected = uploads.get(slot);
        boolean removing = removals.contains(slot);
        String name = selected != null ? selected.getFileName().toString() : saved.name();
        VBox details = new VBox(3, label(name, "field-label"));
        details.setMinWidth(0);
        HBox.setHgrow(details, Priority.ALWAYS);
        if (selected != null || removing) {
            details.getChildren().add(label(removing ? "Za uklanjanje" : "Odabrano · još nije sačuvano", "secondary"));
        } else {
            String metadata = sizeLabel(saved.sizeBytes()) + "  ·  Verzija " + saved.version();
            details.getChildren().add(label(metadata, "secondary"));
            switch (saved.integrity()) {
                case VERIFIED -> details.getChildren().add(label("Lokalna kopija provjerena", "secondary"));
                case MISMATCH -> details.getChildren().add(label("Sadržaj kopije je izmijenjen. Zamijenite PDF.", "error"));
                case UNAVAILABLE -> details.getChildren().add(label("Kopija nije dostupna. Provjerite spremište ili zamijenite PDF.", "error"));
                case UNCHECKED -> { }
            }
        }
        HBox actions = new HBox(8, details);
        actions.setAlignment(Pos.CENTER_LEFT);
        if (applicable && !removing) {
            Button choose = new Button("Zamijeni PDF");
            choose.setOnAction(event -> {
                File file = chooser().showOpenDialog(pane.getScene().getWindow());
                if (file != null) {
                    uploads.put(slot, file.toPath());
                    changed.run();
                    showFiles(files, slot.first(), true);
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
            changed.run();
            showFiles(files, slot.first(), applicable);
        });
        actions.getChildren().add(remove);
        return actions;
    }

    private static FileChooser chooser() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Odaberite PDF");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokumenti", "*.pdf", "*.PDF"));
        return chooser;
    }

    private static String sizeLabel(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        boolean mb = bytes >= 1024 * 1024;
        BigDecimal value = BigDecimal.valueOf(bytes).divide(BigDecimal.valueOf(mb ? 1024 * 1024 : 1024),
                2, RoundingMode.HALF_UP);
        return KonkursLabels.number(value).replace('.', ',') + (mb ? " MB" : " KB");
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add(style);
        return label;
    }
}
