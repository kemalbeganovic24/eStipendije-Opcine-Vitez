package org.example.controller;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Integrity;
import org.example.model.DraftDocument.Slot;
import org.example.model.RequiredDocument;
import org.example.model.TipDokumenta;
import org.example.model.DokumentObrasca;
import org.example.model.HouseholdMember;
import org.example.service.ApplicationDraft;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("integration")
@EnabledIfSystemProperty(named = "ves44.test.ui", matches = "true")
class DraftAttachmentsIntegrationTest {
    @TempDir Path directory;
    private VBox pane;
    private Label status;
    private DraftAttachments files;

    @Test
    void managesMultipleCopiesAndWarnsWhenSavedPdfChanged() throws Exception {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        var saved = new Slot(9, null, 2);
        File one = directory.resolve("prvi.pdf").toFile();
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(one);
        }
        File three = Files.copy(one.toPath(), directory.resolve("treći.PDF")).toFile();
        File invalid = Files.writeString(directory.resolve("slika.pdf"), "PNG slika").toFile();
        File large = Files.write(directory.resolve("veliki.pdf"), new byte[2049]).toFile();
        Platform.startup(() -> Platform.setImplicitExit(false));
        try {
            initialize(saved);
            choose("Zamijeni PDF", one);
            assertEquals(one.toPath(), fx(files::uploads).get(saved));
            assertTrue(fx(() -> pane.lookupAll(".label").stream().anyMatch(node ->
                    node instanceof Label label && label.getText().contains("verzija 2 („CIPS.pdf”) ostaje u historiji"))));
            choose("Zamijeni PDF", invalid);
            assertTrue(fx(status::getText).contains("slika.pdf"));
            assertEquals(one.toPath(), fx(files::uploads).get(saved));
            fx(() -> {
                button(pane, "Poništi").fire();
                return null;
            });
            assertTrue(fx(files::uploads).isEmpty());
            choose("Dodaj još PDF-ova", one, large);
            assertTrue(fx(status::getText).contains("2 KB"));
            assertTrue(fx(files::uploads).isEmpty());
            choose("Dodaj još PDF-ova", one, three);
            assertEquals(Map.of(new Slot(9, null), one.toPath(), new Slot(9, null, 3), three.toPath()),
                    fx(files::uploads));
            assertTrue(fx(status::getText).isEmpty());
            fx(() -> {
                var id = DokumentObrasca.LICNA_KARTA.zahtjev(1, 1, 1);
                id.setId(11L);
                var school = DokumentObrasca.POTVRDA_SKOL.zahtjev(1, 1, 2);
                school.setId(12L);
                files.reset(new ApplicationDraft(null, null, List.of(), List.of(), List.of(id, school),
                        Map.of(1, new TipDokumenta(1, "LICNA_KARTA", "Lična karta"),
                                2, new TipDokumenta(2, "POTVRDA_SKOL", "Potvrda o školovanju")), Map.of()));
                var studies = new ApplicationDraft.Studies(null, null, null, null, null, null);
                files.display(1, studies, List.of());
                assertEquals(2, pane.lookupAll(".button").size());
                assertTrue(hasText("Obavezno"));
                assertTrue(hasText("Uslovno"));
                assertTrue(hasText("Ako se brat ili sestra školuju"));
                files.display(1, studies, List.of(new HouseholdMember(-1, "Test Sestra",
                        HouseholdMember.Relation.SESTRA, 2011, HouseholdMember.MemberStatus.STUDENT_UCENIK,
                        false, List.of())));
                assertTrue(hasText("Test Sestra"));
                assertTrue(hasText("0 od 2"));
                assertEquals(2, pane.lookupAll(".required").size());
                return null;
            });
            choose("Dodaj PDF", one);
            assertEquals(1, fx(files::uploads).size());
            assertTrue(fx(() -> hasText("1 od 2")));
            choose("Dodaj PDF", three);
            assertEquals(Set.of(new Slot(11, null), new Slot(12, null)), fx(files::uploads).keySet());
            assertTrue(fx(() -> hasText("2 od 2")));
            fx(() -> {
                files.reset(new ApplicationDraft(null, new org.example.model.Application(1L, 1L, 1L),
                        List.of(), List.of(), List.of(), Map.of(), Map.of()));
                var father = new HouseholdMember(-1, "Test Otac", HouseholdMember.Relation.OTAC, 1970,
                        HouseholdMember.MemberStatus.ZAPOSLEN, false, List.of(new HouseholdMember.Income(
                        HouseholdMember.IncomeType.PLATA, null, java.math.BigDecimal.TEN)));
                var mother = new HouseholdMember(-2, "Test Majka", HouseholdMember.Relation.MAJKA, 1960,
                        HouseholdMember.MemberStatus.PENZIONER, false, List.of(new HouseholdMember.Income(
                        HouseholdMember.IncomeType.PENZIJA, null, java.math.BigDecimal.ONE)));
                files.display(1, new ApplicationDraft.Studies(null, null, null, null, null, null), List.of(father, mother));
                assertTrue(hasText("Platna lista – Test Otac"));
                assertTrue(hasText("Penzioni ček – Test Majka"));
                assertEquals(2, pane.lookupAll(".required").size());
                return null;
            });
            choose("Dodaj PDF", one);
            choose("Dodaj PDF", three);
            assertEquals(Set.of(new Slot(0, -1L, 1, HouseholdMember.IncomeType.PLATA),
                    new Slot(0, -2L, 1, HouseholdMember.IncomeType.PENZIJA)), fx(files::uploads).keySet());
        } finally {
            Platform.exit();
        }
    }

    private boolean hasText(String text) {
        return pane.lookupAll(".label").stream().anyMatch(node ->
                node instanceof Label label && label.getText().contains(text));
    }

    private void initialize(Slot saved) throws Exception {
        fx(() -> {
            pane = new VBox();
            status = new Label();
            ThemeManager.apply(new Scene(pane, 640, 540));
            files = new DraftAttachments(pane, pane, status);
            var requirement = new RequiredDocument();
            requirement.setId(9L);
            requirement.setTipDokumentaId(1);
            requirement.setMaksimalnoBajta(2048L);
            var previous = new DraftDocument.PreviousVersion(1, "Stari.pdf", 512, LocalDateTime.of(2026, 1, 10, 12, 0));
            var document = new DraftDocument(saved, "CIPS.pdf", 2, 1024, "test.pdf", "a".repeat(64),
                    Integrity.MISMATCH, List.of(previous));
            files.reset(new ApplicationDraft(null, null, List.of(), List.of(), List.of(requirement),
                    Map.of(1, new TipDokumenta(1, "POTVRDA", "Potvrda")), Map.of(saved, document)));
            files.display(1, new ApplicationDraft.Studies(null, null, null, null, null, null), List.of());
            pane.applyCss();
            pane.layout();
            var history = (TitledPane) pane.lookup(".titled-pane");
            assertFalse(history.isExpanded());
            history.setExpanded(true);
            var entry = (Label) ((VBox) history.getContent()).getChildren().getFirst();
            assertTrue(entry.getText().contains("Verzija 1  ·  Stari.pdf"));
            assertTrue(entry.getText().contains("10.01.2026. 13:00"));
            assertTrue(pane.lookupAll(".error").stream().anyMatch(node ->
                    node instanceof Label label && label.getText().contains("izmijenjen")));
            button(pane, "Ukloni").fire();
            assertEquals(Set.of(saved), files.removals());
            button(pane, "Vrati").fire();
            assertTrue(files.removals().isEmpty());
            return null;
        });
    }

    private void choose(String action, File... selection) throws Exception {
        var completed = new CountDownLatch(1);
        fx(() -> {
            pane.disableProperty().addListener((obs, old, disabled) -> {
                if (!disabled) {
                    completed.countDown();
                }
            });
            try (var ignored = mockConstruction(FileChooser.class, (chooser, context) -> {
                when(chooser.getExtensionFilters()).thenReturn(FXCollections.observableArrayList());
                when(chooser.showOpenMultipleDialog(any())).thenReturn(List.of(selection));
                when(chooser.showOpenDialog(any())).thenReturn(selection[0]);
            })) {
                button(pane, action).fire();
                assertTrue(pane.isDisabled());
            }
            return null;
        });
        assertTrue(completed.await(15, TimeUnit.SECONDS));
    }

    private static <T> T fx(Callable<T> operation) throws Exception {
        var task = new FutureTask<>(operation);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }

    private Button button(VBox pane, String name) {
        return pane.lookupAll(".button").stream().map(Button.class::cast)
                .filter(b -> name.equals(b.getText())).findFirst().orElseThrow();
    }
}
