package org.example.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import javafx.stage.FileChooser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.service.DocumentPreview;
import org.example.model.Application;
import org.example.model.AuthUser;
import org.example.model.HouseholdMember;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.PredlozakKategorije;
import org.example.model.Role;
import org.example.model.StatusKonkursa;
import org.example.model.Student;
import org.example.model.User;
import org.example.service.ApplicationDraft;
import org.example.service.ApplicationImportService;
import org.example.service.ApplicationListService;
import org.example.service.ApplicationService;
import org.example.service.AssignmentDistributionService;
import org.example.service.KonkursInputs;
import org.example.service.KonkursService;
import org.example.util.Session;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.function.Executable;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("integration")
class CompetitionsScreenIntegrationTest {

    @BeforeAll
    static void start() {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
    }

    @AfterAll
    static void stop() {
        Platform.exit();
    }

    @Test
    void reportPreviewNavigatesAndDownloadsSamePdf(@TempDir Path directory) throws Exception {
        var target = directory.resolve("Prijava-42.pdf");
        var bytes = new ByteArrayOutputStream();
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.addPage(new PDPage());
            pdf.save(bytes);
        }
        byte[] data = bytes.toByteArray();
        var preview = DocumentPreview.forReport(data);
        var first = preview.render(0, 2.0);
        fx(() -> {
            var admin = new User(1, "Test", "Admin", "test.admin", null, null, true);
            admin.setId(1L);
            Session.setCurrentUser(new AuthUser(admin, Role.ADMIN));
            var access = mock(DocumentPreviewWindow.AccessCheck.class);
            try (var tasks = synchronousTasks();
                 var dialogs = mockConstruction(FileChooser.class, (dialog, context) -> {
                     when(dialog.getExtensionFilters()).thenReturn(javafx.collections.FXCollections.observableArrayList());
                     when(dialog.showSaveDialog(any())).thenReturn(context.getCount() == 1 ? null : target.toFile());
                 })) {
                DocumentPreviewWindow.showReport(null, Session.getCurrentUser(), 42, "Test Kandidat",
                        data, preview, first, access);
                Window window = Window.getWindows().getLast();
                try {
                    var root = window.getScene().getRoot();
                    assertTrue(dialogs.constructed().isEmpty());
                    assertTrue(button(root, "‹ Prethodna").isDisabled());
                    button(root, "Sljedeća ›").fire();
                    assertTrue(button(root, "Sljedeća ›").isDisabled());
                    button(root, "Preuzmi PDF").fire();
                    assertFalse(Files.exists(target));
                    button(root, "Preuzmi PDF").fire();
                    assertArrayEquals(data, Files.readAllBytes(target));
                    verify(access, times(3)).verify();
                    assertTrue(window.isShowing());
                } finally {
                    window.hide();
                }
            }
        });
    }

    @Test
    void invalidDocumentNumberShowsErrorBeforeFileChooser() throws Exception {
        fx(() -> {
            RankingWindow.show(null, "Rang-lista", List.of(), List.of(), "test.pdf");
            Window window = Window.getWindows().getLast();
            try {
                Parent root = window.getScene().getRoot();
                ((TextField) root.lookup(".text-field")).setText("???");
                button(root, "Preuzmi PDF").fire();
                Label error = (Label) root.lookup(".status-message");
                assertTrue(error.isVisible());
                assertTrue(error.getText().contains("broj akta"));
            } finally {
                window.hide();
            }
        });
    }

    private void fx(Executable action) throws Exception {
        var check = new FutureTask<Void>(() -> {
            assertDoesNotThrow(action);
            return null;
        });
        Platform.runLater(check);
        try {
            check.get(30, TimeUnit.SECONDS);
        } finally {
            Session.clear();
        }
    }

    // Izvrši učitavanje na JavaFX niti s probnim podacima, bez pristupa bazi.
    private static MockedStatic<AccountTask> synchronousTasks() {
        return mockStatic(AccountTask.class, invocation -> {
            if (!invocation.getMethod().getName().equals("run")) {
                return invocation.callRealMethod();
            }
            Callable<?> operation = invocation.getArgument(2);
            Consumer<Object> success = invocation.getArgument(3);
            success.accept(operation.call());
            return null;
        });
    }

    @Test
    void onlyAdminCanPreviewAndConfirmImportFromApplicationsList(@TempDir Path folder) throws Exception {
        fx(() -> {
            var user = new User(1, "Test", "Admin", "test.admin", null, null, true);
            user.setId(1L);
            Session.setCurrentUser(new AuthUser(user, Role.ADMIN));
            var actor = Session.getCurrentUser();
            var target = new ApplicationImportService.Target(1, 2, "Konkurs", "Kategorija");
            var preview = mock(ApplicationImportService.Preview.class);
            when(preview.rows()).thenReturn(List.of(new ApplicationImportService.Row(2, "Test Student", "test.student",
                    "Fakultet", new BigDecimal("9.20"), true)));
            var path = folder.resolve("prijave.xlsx");
            var owner = new javafx.stage.Stage();
            try (var lists = mockConstruction(ApplicationListService.class);
                 var competitions = mockConstruction(KonkursService.class);
                 var imports = mockConstruction(ApplicationImportService.class, (service, context) -> {
                     when(service.targets(actor)).thenReturn(List.of(target));
                     when(service.preview(actor, target, path)).thenReturn(preview);
                     when(service.save(actor, preview)).thenReturn(new ApplicationImportService.Result(1, 1));
                 });
                 var files = mockConstruction(FileChooser.class, (file, context) -> {
                     when(file.getExtensionFilters()).thenReturn(javafx.collections.FXCollections.observableArrayList());
                     when(file.showSaveDialog(any())).thenReturn(path.toFile());
                     when(file.showOpenDialog(any())).thenReturn(path.toFile());
                 });
                 var tasks = synchronousTasks()) {
                var resource = getClass().getResource("/view/applications-list.fxml");
                var loader = new FXMLLoader(resource);
                owner.setScene(new Scene(loader.load(), 960, 700));
                owner.show();
                Button open = (Button) loader.getNamespace().get("importButton");
                assertTrue(open.isVisible());
                var interact = new FutureTask<Void>(() -> {
                    var window = Window.getWindows().getLast();
                    try {
                        var root = window.getScene().getRoot();
                        var save = button(root, "Uvezi nacrte");
                        assertTrue(save.isDisabled());
                        button(root, "Excel predložak").fire();
                        assertTrue(Files.size(path) > 0);
                        button(root, "Odaberi datoteku").fire();
                        assertEquals(1, ((TableView<?>) root.lookup(".table-view")).getItems().size());
                        assertFalse(save.isDisabled());
                        verify(imports.constructed().getFirst(), never()).save(any(), any());
                        save.fire();
                    } finally {
                        window.hide();
                    }
                    return null;
                });
                Platform.runLater(interact);
                open.fire();
                assertTrue(interact.isDone());
                interact.get();
                verify(imports.constructed().getFirst()).save(actor, preview);
                assertTrue(((Label) loader.getNamespace().get("statusMessage")).getText().contains("Uvezeno nacrta: 1"));

                Session.setCurrentUser(new AuthUser(user, Role.KOMISIJA));
                var committee = new FXMLLoader(resource);
                committee.load();
                var hidden = (Button) committee.getNamespace().get("importButton");
                assertFalse(hidden.isVisible());
                assertFalse(hidden.isManaged());
            } finally {
                owner.hide();
            }
        });
    }

    @Test
    void filtersAndRefreshesWithoutChangingTheSelectedCompetition() throws Exception {
        fx(this::checkScreen);
    }

    private void checkScreen() throws Exception {
        User admin = new User(1, "Test", "Admin", "test.admin", null, null, true);
        admin.setId(1L);
        Session.setCurrentUser(new AuthUser(admin, Role.ADMIN));
        Konkurs old = competition(1, "Općinske stipendije", "2025/2026", StatusKonkursa.ZATVOREN);
        Konkurs open = competition(2, "Općinske stipendije", "2026/2027", StatusKonkursa.OTVOREN);
        Konkurs draft = competition(3, "Sportske stipendije", "2026/2027", StatusKonkursa.NACRT);

        try (var services = mockConstruction(KonkursService.class, (service, context) -> {
            when(service.listCompetitions()).thenReturn(List.of(old, open, draft));
            when(service.getCompetition(2L)).thenReturn(open);
            when(service.getCompetition(3L)).thenReturn(draft);
        }); var distribution = mockConstruction(AssignmentDistributionService.class, (service, context) ->
                when(service.overview(any(), anyLong())).thenReturn(
                        new AssignmentDistributionService.Overview(0, 0, 0, Map.of())));
             var tasks = synchronousTasks()) {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/competitions.fxml"));
            Parent root = loader.load();
            ThemeManager.apply(new Scene(root, 840, 480));
            root.applyCss();
            root.layout();
            var nodes = loader.getNamespace();
            var search = (TextField) nodes.get("searchField");
            var status = (ComboBox<?>) nodes.get("statusFilter");
            var year = (ComboBox<?>) nodes.get("yearFilter");
            var table = (TableView<?>) nodes.get("competitionsTable");
            var count = (Label) nodes.get("competitionCount");
            var details = (Parent) nodes.get("detail");

            assertEquals(List.of("Sve godine", "2026/2027", "2025/2026"),
                    year.getItems().stream().map(Object::toString).toList());
            assertEquals(3, table.getItems().size());
            table.getSelectionModel().select(1);
            search.setText("opcinske");
            assertEquals(2, table.getItems().size());
            year.getSelectionModel().select(1);
            assertEquals("1 konkurs", count.getText());
            assertSame(open, table.getSelectionModel().getSelectedItem());
            assertTrue(details.isVisible());
            assertTrue(((Button) nodes.get("addTemplatesButton")).isDisabled());
            assertTrue(((Button) nodes.get("distributeButton")).isDisabled());
            assertEquals("0", ((Label) nodes.get("pendingCount")).getText());
            var service = services.constructed().getFirst();
            verify(service).listCompetitions();
            verify(service).getCompetition(2L);
            button(root, "Osvježi").fire();
            assertEquals(List.of(open), table.getItems());
            assertSame(open, table.getSelectionModel().getSelectedItem());
            status.getSelectionModel().select(1); // Nacrt
            assertTrue(table.getItems().isEmpty());
            assertFalse(details.isVisible());
            assertTrue(table.getSelectionModel().isEmpty());
            search.clear();
            assertEquals(List.of(draft), table.getItems());
            button(root, "Očisti filtere").fire();
            assertEquals(List.of(old, open, draft), table.getItems());
            assertTrue(table.getSelectionModel().isEmpty());

            year.getSelectionModel().select(2);
            when(service.listCompetitions()).thenReturn(List.of(draft));
            button(root, "Osvježi").fire();
            assertEquals("Sve godine", year.getValue().toString());
            assertEquals(List.of(draft), table.getItems());
            table.getSelectionModel().selectFirst();
            assertFalse(((Button) nodes.get("addTemplatesButton")).isDisabled());
        }
    }

    @Test
    void matchesDocumentsToCategoryAndPreviewsConditionalRequirements() throws Exception {
        fx(() -> {
            var a = new Kategorija(1L, "Visok prosjek ocjena", "", 2L, null, true);
            var c = new Kategorija(1L, PredlozakKategorije.C.naziv(), "", 3L, null, true);
            a.setId(5L);
            c.setId(9L);
            var form = KonkursForms.documentTemplate(List.of(a, c), 9L);
            assertEquals(new KonkursForms.DocumentTemplate(9L, PredlozakKategorije.C), form.reader().get());
            var labels = form.node().lookupAll(".label").stream().map(n -> ((Label) n).getText()).toList();
            assertTrue(labels.contains("Obavezni (6)"));
            assertTrue(labels.contains("Uslovni (5)"));
        });
    }

    @Test
    void addsOnlyNewCategoriesWithEnteredQuotas() throws Exception {
        fx(() -> {
            var existing = new Kategorija(1L, "Deficitarna zanimanja", null, 3L, null, true);
            var form = KonkursForms.categoryTemplates(List.of(existing), 12);
            assertNull(form.node().lookup("#quotaB"));
            ((TextField) form.node().lookup("#quotaBB1")).setText("2");
            var quotaC = (TextField) form.node().lookup("#quotaC");
            var summary = (Label) form.node().lookup("#templateQuota");
            quotaC.setText("11");
            assertTrue(summary.getText().contains("Prekoračenje: 1"));
            quotaC.setText("10");
            assertTrue(summary.getText().contains("Zbir novih kvota: 12"));
            assertFalse(summary.getStyleClass().contains("error"));
            assertEquals(List.of(
                    new KonkursInputs.Category(PredlozakKategorije.BB1.naziv(), PredlozakKategorije.BB1.opis(),
                            "2", null, true),
                    new KonkursInputs.Category(PredlozakKategorije.C.naziv(), PredlozakKategorije.C.opis(),
                            "10", null, true)), form.reader().get());
        });
    }

    @Test
    void showsSavedCategoryAndUpdatesDescriptionOnStudentSelection() throws Exception {
        fx(() -> {
            User user = new User(2, "Test", "Student", "test.student", null, null, true);
            user.setId(2L);
            Session.setCurrentUser(new AuthUser(user, Role.STUDENT));
            var actor = Session.getCurrentUser();
            var open = competition(1, "Stipendije", "2026/2027", StatusKonkursa.OTVOREN);
            var student = new Student(2L, LocalDate.of(2006, 1, 1), "Adresa", "Vitez", "Vitez");
            var bb1 = new Kategorija(1L, PredlozakKategorije.BB1.naziv(), PredlozakKategorije.BB1.opis(),
                    3L, null, true);
            bb1.setId(10L);
            var a = new Kategorija(1L, PredlozakKategorije.A.naziv(), PredlozakKategorije.A.opis(),
                    5L, new BigDecimal("8.5"), true);
            a.setId(11L);
            var applicant = new HouseholdMember(0, "Test Student", HouseholdMember.Relation.STUDENT, 2006,
                    HouseholdMember.MemberStatus.STUDENT_UCENIK, true, List.of());
            var draft = new ApplicationDraft(student, new Application(2L, 1L, 11L), List.of(bb1, a),
                    List.of(applicant), List.of(), Map.of(), Map.of());
            try (var services = mockConstruction(ApplicationService.class, (service, context) -> {
                when(service.available(actor)).thenReturn(List.of(open));
                when(service.open(actor, 1L)).thenReturn(draft);
            }); var tasks = synchronousTasks()) {
                var loader = new FXMLLoader(getClass().getResource("/view/application.fxml"));
                Parent page = loader.load();
                ThemeManager.apply(new Scene(page, 840, 600));
                page.applyCss();
                page.layout();
                var choice = (ComboBox<?>) loader.getNamespace().get("category");
                var info = (Label) loader.getNamespace().get("categoryInfo");
                assertEquals(a.getNaziv(), choice.getValue().toString());
                assertTrue(info.getText().contains("Minimalni prosjek: 8,5"));
                choice.getSelectionModel().selectFirst();
                assertTrue(info.getText().contains("Bez bodovanja"));
                assertTrue(info.getText().contains("Kvota stipendija: 3"));
                assertFalse(info.getText().contains("Minimalni prosjek"));
                checkApplicationSteps(loader);
            }
        });
    }

    private void checkApplicationSteps(FXMLLoader loader) {
        var nodes = loader.getNamespace();
        Button next = (Button) nodes.get("next");
        next.fire();
        assertTrue(((Label) nodes.get("status")).getText().contains("Ime roditelja"));
        ((TextField) nodes.get("parent")).setText("Test");
        ((TextField) nodes.get("phone")).setText("abc123");
        next.fire();
        assertTrue(((Label) nodes.get("status")).getText().contains("Telefon"));
        ((TextField) nodes.get("phone")).setText("061 123 456");
        next.fire();
        var year = (ComboBox<?>) nodes.get("year");
        assertEquals(List.of(1, 2, 3, 4, 5, 6), year.getItems());
        for (var id : List.of("university", "faculty", "program")) {
            ((TextField) nodes.get(id)).setText("Test");
        }
        year.getSelectionModel().selectLast();
        ((ComboBox<?>) nodes.get("cycle")).getSelectionModel().selectFirst();
        ((TextField) nodes.get("average")).setText("10,01");
        next.fire();
        assertTrue(((Label) nodes.get("status")).getText().contains("Prosjek"));
        ((TextField) nodes.get("average")).setText("9,2");
        ((TextField) nodes.get("faculty")).setText("123");
        next.fire();
        assertTrue(((Label) nodes.get("status")).getText().contains("Fakultet"));
        ((TextField) nodes.get("faculty")).setText("Test");
        next.fire();
        var family = (Parent) nodes.get("family");
        assertTrue(family.isVisible());
        Button addIncome = button(family, "Dodaj primanje");
        addIncome.fire();
        assertTrue(addIncome.isDisabled());
        var amount = (TextField) family.lookup(".details .text-field");
        amount.setText("1200,55");
        var total = (Label) nodes.get("totalIncome");
        var average = (Label) nodes.get("averageIncome");
        assertEquals("1.200,55 KM", total.getText());
        ((Button) nodes.get("addMember")).fire();
        assertEquals("600,28 KM", average.getText());
        button(family, "Ukloni člana").fire();
        assertEquals(total.getText(), average.getText());
        amount.setText("-1");
        assertTrue(((Label) nodes.get("incomeError")).isVisible());
        button(family, "Ukloni").fire();
        assertFalse(addIncome.isDisabled());
        assertEquals("0,00 KM", total.getText());
    }

    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    private static Konkurs competition(long id, String name, String year, StatusKonkursa status) {
        Konkurs competition = new Konkurs();
        competition.setId(id);
        competition.setNaziv(name);
        competition.setAkademskaGodina(year);
        competition.setStatus(status);
        return competition;
    }
}
