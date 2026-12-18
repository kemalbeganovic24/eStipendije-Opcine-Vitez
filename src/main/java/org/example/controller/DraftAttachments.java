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
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        draft.documents().keySet().forEach(slot -> rows.putIfAbsent(slot, null));
        uploads.keySet().forEach(slot -> rows.putIfAbsent(slot, null));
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
                String size = requirement.getMaksimalnoBajta() == null ? "" :
                        "  ·  do " + requirement.getMaksimalnoBajta() + " bajtova";
                card.getChildren().addAll(label(title, "section-title"), label(person + "  ·  "
                        + (requirement.isObavezan() ? "Obavezno" : "Opcionalno") + size, "secondary"));
                if (requirement.getNapomena() != null) {
                    card.getChildren().add(label(requirement.getNapomena(), "secondary"));
                }
            }
            HBox actions = new HBox(8);
            actions.setAlignment(Pos.CENTER_LEFT);
            showFile(actions, slot, requirement != null);
            card.getChildren().add(actions);
            pane.getChildren().add(card);
        });
    }

    private void showFile(HBox actions, Slot slot, boolean applicable) {
        DraftDocument saved = draft.documents().get(slot);
        Path selected = uploads.get(slot);
        boolean removing = removals.contains(slot);
        String name = selected != null ? selected.getFileName().toString()
                : saved == null ? "Nema priloga" : removing ? "Za uklanjanje · " + saved.name() : saved.name();
        Label filename = label(name, "secondary");
        filename.setMinWidth(0);
        filename.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(filename, Priority.ALWAYS);
        actions.getChildren().setAll(filename);
        if (applicable && !removing) {
            Button choose = new Button(selected == null && saved == null ? "Dodaj PDF" : "Zamijeni PDF");
            choose.setOnAction(event -> {
                FileChooser chooser = new FileChooser();
                chooser.setTitle("Odaberite PDF dokument");
                chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokumenti", "*.pdf", "*.PDF"));
                File file = chooser.showOpenDialog(pane.getScene().getWindow());
                if (file != null) {
                    uploads.put(slot, file.toPath());
                    changed.run();
                    showFile(actions, slot, true);
                }
            });
            actions.getChildren().add(choose);
        }
        if (selected != null || saved != null) {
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
                if (!applicable && saved == null) {
                    pane.getChildren().remove(actions.getParent());
                } else {
                    showFile(actions, slot, applicable);
                }
            });
            actions.getChildren().add(remove);
        }
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add(style);
        return label;
    }
}
