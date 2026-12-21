package org.example.controller;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Integrity;
import org.example.model.DraftDocument.Slot;
import org.example.model.RequiredDocument;
import org.example.service.ApplicationDraft;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("integration")
@EnabledIfSystemProperty(named = "ves44.test.ui", matches = "true")
class DraftAttachmentsIntegrationTest {
    @Test
    void managesMultipleCopiesAndWarnsWhenSavedPdfChanged() throws Exception {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        var task = new FutureTask<Void>(() -> {
            VBox pane = new VBox();
            ThemeManager.apply(new Scene(pane, 640, 540));
            var files = new DraftAttachments(pane, () -> {});
            var requirement = new RequiredDocument();
            requirement.setId(9L);
            requirement.setTipDokumentaId(1);
            var saved = new Slot(9, null, 2);
            var document = new DraftDocument(saved, "CIPS.pdf", 1, 1024, "test.pdf", "a".repeat(64), Integrity.MISMATCH);
            files.reset(new ApplicationDraft(null, null, List.of(), List.of(), List.of(requirement),
                    Map.of(1, "Potvrda"), Map.of(saved, document)));
            files.display(1, new ApplicationDraft.Studies(null, null, null, null, null, null), List.of());
            pane.applyCss();
            pane.layout();
            assertTrue(pane.lookupAll(".error").stream().anyMatch(node ->
                    node instanceof Label label && label.getText().contains("izmijenjen")));
            button(pane, "Ukloni").fire();
            assertEquals(Set.of(saved), files.removals());
            button(pane, "Vrati").fire();
            assertTrue(files.removals().isEmpty());

            File one = new File("prvi.pdf");
            File three = new File("treći.pdf");
            try (var ignored = mockConstruction(FileChooser.class, (chooser, context) -> {
                when(chooser.getExtensionFilters()).thenReturn(FXCollections.observableArrayList());
                when(chooser.showOpenMultipleDialog(any())).thenReturn(List.of(one, three));
                when(chooser.showOpenDialog(any())).thenReturn(one);
            })) {
                button(pane, "Zamijeni PDF").fire();
                assertEquals(one.toPath(), files.uploads().get(saved));
                button(pane, "Poništi").fire();
                assertTrue(files.uploads().isEmpty());
                button(pane, "Dodaj još PDF-ova").fire();
                assertEquals(Map.of(new Slot(9, null), one.toPath(), new Slot(9, null, 3), three.toPath()),
                        files.uploads());
            }
            return null;
        });
        Platform.startup(task);
        try {
            task.get(30, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }

    private Button button(VBox pane, String name) {
        return pane.lookupAll(".button").stream().map(Button.class::cast)
                .filter(b -> name.equals(b.getText())).findFirst().orElseThrow();
    }
}
