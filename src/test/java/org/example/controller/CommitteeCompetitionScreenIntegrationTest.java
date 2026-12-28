package org.example.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.fxml.LoadException;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import org.example.model.*;
import org.example.service.ApplicationDetailsService;
import org.example.service.CommitteeCompetitionService;
import org.example.service.ScoringService;
import org.example.util.Session;
import org.example.util.DateTimes;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.function.Executable;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("integration")
class CommitteeCompetitionScreenIntegrationTest {
    @BeforeAll static void start() {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
    }
    @AfterAll static void stop() { Platform.exit(); }

    @Test void committeeNavigationShowsReadOnlyOpenAndClosedDetails() throws Exception {
        fx(() -> {
            login(Role.KOMISIJA);
            var actor = Session.getCurrentUser();
            var open = contest(10, StatusKonkursa.OTVOREN);
            var closed = contest(20, StatusKonkursa.ZATVOREN);
            try (var services = mockConstruction(CommitteeCompetitionService.class, (service, context) -> {
                when(service.list(actor)).thenReturn(List.of(open, closed));
                when(service.details(actor, 10)).thenReturn(details(open));
                when(service.details(actor, 20)).thenReturn(details(closed));
            }); var tasks = synchronousTasks()) {
                var loader = new FXMLLoader(getClass().getResource("/view/main.fxml"));
                Parent root = loader.load();
                ThemeManager.apply(new Scene(root, 1100, 700));
                var nav = (Button) loader.getNamespace().get("competitionsItem");
                assertTrue(nav.isVisible());
                nav.fire();
                root.applyCss();
                root.layout();
                var table = (TableView<?>) root.lookup("#competitions");
                assertNotNull(table);
                assertEquals(2, table.getItems().size());
                table.getSelectionModel().select(0);
                assertTrue(((Label) root.lookup("#permission")).getText().contains("Samo čitanje"));
                table.getSelectionModel().select(1);
                assertTrue(((Label) root.lookup("#permission")).getText().contains("Bodujte"));
                var buttons = root.lookupAll(".button").stream().filter(Button.class::isInstance)
                        .map(Button.class::cast).map(Button::getText).toList();
                assertFalse(buttons.contains("Novi konkurs"));
                assertFalse(buttons.contains("Uredi osnovne podatke"));
                assertFalse(buttons.contains("Dodaj"));
                assertFalse(buttons.contains("Imenuj"));
                assertFalse(buttons.contains("Raspodijeli prijave"));
            }
        });
    }

    @Test void scoringButtonFollowsGuardedViewAndIsHiddenBeforeLoad() throws Exception {
        fx(() -> {
            login(Role.KOMISIJA);
            var actor = Session.getCurrentUser();
            var app = new Application(101L, 10L, 1L);
            app.setId(1L);
            app.setStatus(StatusPrijave.PODNESENA);
            var candidate = new User(3, "Test", "Student", "student", null, null, true);
            candidate.setId(101L);
            var detail = new ApplicationDetailsService.ApplicationDetails(
                    app, new Student(),
                    new AuthUser(candidate, Role.STUDENT),
                    contest(10, StatusKonkursa.OTVOREN),
                    List.of(), List.of(), false);
            try (var details = mockConstruction(ApplicationDetailsService.class, (service, context) ->
                        when(service.getAssignedDetails(actor, 1L)).thenReturn(detail));
                 var scoring = mockConstruction(ScoringService.class, (service, context) ->
                        when(service.view(actor, 1L)).thenReturn(new ScoringService.ScoreView(List.of(), false)));
                 var tasks = synchronousTasks()) {
                var loader = new FXMLLoader(getClass().getResource("/view/application-details.fxml"));
                loader.load();
                ApplicationDetailsController controller = loader.getController();
                var button = (Button) loader.getNamespace().get("calculateButton");
                assertFalse(button.isVisible());
                controller.setApplicationId(1);
                assertFalse(button.isVisible());
                assertFalse(button.isManaged());
                var service = scoring.constructed().getFirst();
                when(service.view(actor, 1L)).thenReturn(new ScoringService.ScoreView(List.of(), true));
                when(details.constructed().getFirst().getAssignedDetails(actor, 1L)).thenReturn(
                        new ApplicationDetailsService.ApplicationDetails(app, new Student(),
                                new AuthUser(candidate, Role.STUDENT), contest(10, StatusKonkursa.ZATVOREN),
                                List.of(), List.of(), true));
                controller.setApplicationId(1);
                assertTrue(button.isVisible());
                assertFalse(button.isDisabled());
                when(service.view(actor, 1L)).thenReturn(new ScoringService.ScoreView(List.of(), false));
                controller.setApplicationId(1);
                assertFalse(button.isVisible());
            }
        });
    }

    @Test void documentActionsAreHiddenOnOpenAndAvailableOnlyForAuthorizedClosedCompetition() throws Exception {
        fx(() -> {
            login(Role.KOMISIJA);
            var actor = Session.getCurrentUser();
            var app = new Application(101L, 10L, 1L);
            app.setId(1L);
            app.setStatus(StatusPrijave.PODNESENA);
            var candidate = new User(3, "Test", "Student", "student", null, null, true);
            candidate.setId(101L);
            var now = DateTimes.nowUtc();
            var doc = new DocumentPreviewEntry(100L, "Potvrda", "potvrda.pdf", 1000L, 1, now,
                    StatusDokumenta.NA_CEKANJU, null, true, null, null, null);
            var open = contest(10, StatusKonkursa.OTVOREN);
            open.setRokDopune(now.plusDays(1));
            var closed = contest(10, StatusKonkursa.ZATVOREN);
            closed.setRokDopune(now.plusDays(1));
            try (var details = mockConstruction(ApplicationDetailsService.class, (service, context) ->
                         // Even a stale positive permission must not expose actions on an open contest.
                         when(service.getAssignedDetails(actor, 1L)).thenReturn(
                                 new ApplicationDetailsService.ApplicationDetails(app, new Student(),
                                         new AuthUser(candidate, Role.STUDENT), open, List.of(), List.of(doc), true)));
                 var scoring = mockConstruction(ScoringService.class, (service, context) ->
                         when(service.view(actor, 1L)).thenReturn(new ScoringService.ScoreView(List.of(), false)));
                 var tasks = synchronousTasks()) {
                var loader = new FXMLLoader(getClass().getResource("/view/application-details.fxml"));
                loader.load();
                ApplicationDetailsController controller = loader.getController();
                var ns = loader.getNamespace();
                var actions = (HBox) ns.get("reviewActions");
                var approve = (Button) ns.get("approveDocumentButton");
                var reject = (Button) ns.get("rejectDocumentButton");
                var supplement = (Button) ns.get("requestSupplementButton");
                var preview = (Button) ns.get("previewButton");
                var table = (TableView<?>) ns.get("documentsTable");
                assertFalse(actions.isVisible());
                controller.setApplicationId(1);
                table.getSelectionModel().select(0);
                assertFalse(actions.isVisible());
                assertFalse(actions.isManaged());
                assertTrue(approve.isDisabled());
                assertTrue(reject.isDisabled());
                assertTrue(supplement.isDisabled());
                assertFalse(preview.isDisabled());

                var detailsService = details.constructed().getFirst();
                when(detailsService.getAssignedDetails(actor, 1L)).thenReturn(
                        new ApplicationDetailsService.ApplicationDetails(app, new Student(),
                                new AuthUser(candidate, Role.STUDENT), closed, List.of(), List.of(doc), true));
                controller.setApplicationId(1);
                table.getSelectionModel().select(0);
                assertTrue(actions.isVisible());
                assertTrue(actions.isManaged());
                assertFalse(approve.isDisabled());
                assertFalse(reject.isDisabled());
                assertFalse(supplement.isDisabled());
                assertFalse(preview.isDisabled());

                when(detailsService.getAssignedDetails(actor, 1L)).thenReturn(
                        new ApplicationDetailsService.ApplicationDetails(app, new Student(),
                                new AuthUser(candidate, Role.STUDENT), closed, List.of(), List.of(doc), false));
                controller.setApplicationId(1);
                table.getSelectionModel().select(0);
                assertTrue(approve.isDisabled());
                assertTrue(reject.isDisabled());
                assertTrue(supplement.isDisabled());
                assertFalse(preview.isDisabled());
            }
        });
    }

    @Test void studentCannotLoadCommitteeScreenAndNavigationIsHidden() throws Exception {
        fx(() -> {
            login(Role.STUDENT);
            assertThrows(LoadException.class, () ->
                    new FXMLLoader(getClass().getResource("/view/committee-competitions.fxml")).load());
            var loader = new FXMLLoader(getClass().getResource("/view/main.fxml"));
            loader.load();
            assertFalse(((Button) loader.getNamespace().get("competitionsItem")).isVisible());
        });
    }

    private static CommitteeCompetitionService.Details details(Konkurs k) {
        return new CommitteeCompetitionService.Details(k, List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of());
    }

    private static Konkurs contest(long id, StatusKonkursa status) {
        var k = new Konkurs();
        k.setId(id);
        k.setNaziv("Konkurs " + id);
        k.setAkademskaGodina("2026/2027");
        k.setStatus(status);
        return k;
    }

    private static void login(Role role) {
        var user = new User(2, "Test", "Član", "test", null, null, true);
        user.setId(7L);
        Session.setCurrentUser(new AuthUser(user, role));
    }

    private static MockedStatic<AccountTask> synchronousTasks() {
        return mockStatic(AccountTask.class, invocation -> {
            if (!invocation.getMethod().getName().equals("run")) return invocation.callRealMethod();
            Callable<?> operation = invocation.getArgument(2);
            Consumer<Object> success = invocation.getArgument(3);
            success.accept(operation.call());
            return null;
        });
    }

    private static void fx(Executable operation) throws Exception {
        var future = new FutureTask<Void>(() -> { assertDoesNotThrow(operation); return null; });
        Platform.runLater(future);
        try { future.get(30, TimeUnit.SECONDS); }
        finally { Session.clear(); }
    }
}
