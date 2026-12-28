package org.example.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.fxml.LoadException;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import org.example.model.AssignedApplicationRow;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.service.AssignedApplications;
import org.example.service.AssignedApplicationsService;
import org.example.util.Session;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import static org.example.model.StatusDodjele.*;
import static org.example.model.StatusPrijave.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("integration")
class AssignedApplicationsScreenIntegrationTest {
    @BeforeAll static void start() {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
    }

    @AfterAll static void stop() { Platform.exit(); }

    @Test void filtersRefreshAndDetailsUseOnlyCurrentRows() throws Exception {
        fx(() -> {
            login(Role.KOMISIJA);
            var actor = Session.getCurrentUser();
            var date = LocalDateTime.of(2026, 12, 20, 12, 0);
            var a = new AssignedApplicationRow(1, "P-001", 101, 10, "Konkurs A", "2026/2027",
                    PODNESENA, DODIJELJENA, date, date);
            var b = new AssignedApplicationRow(2, "P-002", 102, 20, "Konkurs B", "2026/2027",
                    DOPUNA_TRAZENA, U_OBRADI, date, date);
            try (var services = mockConstruction(AssignedApplicationsService.class, (service, context) ->
                    when(service.load(actor)).thenReturn(new AssignedApplications(List.of(a, b))));
                 var tasks = synchronousTasks()) {
                var loader = new FXMLLoader(getClass().getResource("/view/assigned-applications.fxml"));
                Parent root = loader.load();
                ThemeManager.apply(new Scene(root, 600, 600));
                root.applyCss();
                root.layout();
                AssignedApplicationsController controller = loader.getController();
                var opened = new AtomicLong();
                controller.setOnOpenDetails(opened::set);
                controller.refresh();

                var nodes = loader.getNamespace();
                var table = (TableView<?>) nodes.get("table");
                var count = (Label) nodes.get("count");
                var total = (Label) nodes.get("total");
                var detail = (Button) nodes.get("detailsButton");
                var competitions = (ComboBox<?>) nodes.get("competitionFilter");
                var assignments = (ComboBox<?>) nodes.get("assignmentFilter");
                var search = (TextField) nodes.get("searchField");
                assertEquals(List.of(a, b), table.getItems());
                assertEquals("2", total.getText());
                assertTrue(detail.isDisabled());

                table.getSelectionModel().select(0);
                detail.fire();
                assertEquals(1, opened.get());

                competitions.getSelectionModel().select(2);
                assertEquals(List.of(b), table.getItems());
                assertEquals("1", count.getText());
                assertEquals("2", total.getText());
                assertTrue(detail.isDisabled());
                assignments.getSelectionModel().select(1); // Dodijeljena, while b is U_OBRADI.
                assertTrue(table.getItems().isEmpty());
                button(root, "Očisti filtere").fire();
                assertEquals(List.of(a, b), table.getItems());
                search.setText("P-002");
                button(root, "Pretraži").fire();
                assertEquals(List.of(b), table.getItems());
                table.getSelectionModel().selectFirst();

                var service = services.constructed().getFirst();
                controller.refresh();
                assertEquals("P-002", search.getText());
                assertEquals(b, table.getSelectionModel().getSelectedItem());

                when(service.load(actor)).thenReturn(new AssignedApplications(List.of(a)));
                controller.refresh();
                assertTrue(table.getItems().isEmpty());
                assertTrue(detail.isDisabled());
                assertEquals("1", total.getText());
                assertEquals("0", count.getText());

                button(root, "Očisti filtere").fire();
                assertEquals(List.of(a), table.getItems());
                when(service.load(actor)).thenThrow(new SQLException("test"));
                controller.refresh();
                assertTrue(table.getItems().isEmpty());
                assertTrue(detail.isDisabled());
                assertEquals("—", total.getText());
                assertTrue(((Label) nodes.get("statusMessage")).getText().contains("Radnja nije uspjela"));
            }
        });
    }

    @Test void committeeNavigationUsesDedicatedScreenAndAdminKeepsOriginalLabel() throws Exception {
        fx(() -> {
            login(Role.KOMISIJA);
            var actor = Session.getCurrentUser();
            try (var services = mockConstruction(AssignedApplicationsService.class, (service, context) ->
                    when(service.load(actor)).thenReturn(new AssignedApplications(List.of())));
                 var tasks = synchronousTasks()) {
                var loader = new FXMLLoader(getClass().getResource("/view/main.fxml"));
                Parent root = loader.load();
                ThemeManager.apply(new Scene(root, 1100, 700));
                root.applyCss();
                root.layout();
                var navigation = (Button) loader.getNamespace().get("applicationsListItem");
                assertEquals("Moje dodijeljene prijave", navigation.getText());
                navigation.fire();
                root.applyCss();
                root.layout();
                assertNotNull(root.lookup("#table"));
                assertEquals(1, services.constructed().size());
                navigation.fire();
                verify(services.constructed().getFirst(), times(2)).load(actor);

                login(Role.ADMIN);
                var adminLoader = new FXMLLoader(getClass().getResource("/view/main.fxml"));
                adminLoader.load();
                assertEquals("Lista prijava", ((Button) adminLoader.getNamespace().get("applicationsListItem")).getText());
            }
        });
    }

    @Test void otherRolesCannotLoadDedicatedFxml() throws Exception {
        fx(() -> {
            for (var role : List.of(Role.STUDENT, Role.ADMIN)) {
                login(role);
                assertThrows(LoadException.class, () ->
                        new FXMLLoader(getClass().getResource("/view/assigned-applications.fxml")).load());
            }
        });
    }

    private static void login(Role role) {
        var user = new User(2, "Test", "Korisnik", "test.user", null, null, true);
        user.setId(7L);
        Session.setCurrentUser(new AuthUser(user, role));
    }

    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(b -> text.equals(b.getText())).findFirst().orElseThrow();
    }

    private static MockedStatic<AccountTask> synchronousTasks() {
        return mockStatic(AccountTask.class, invocation -> {
            if (!invocation.getMethod().getName().equals("run")) return invocation.callRealMethod();
            javafx.scene.Node screen = invocation.getArgument(0);
            Label status = invocation.getArgument(1);
            Callable<?> operation = invocation.getArgument(2);
            Consumer<Object> success = invocation.getArgument(3);
            screen.setDisable(true);
            Object result;
            try { result = operation.call(); }
            catch (Exception exception) {
                screen.setDisable(false);
                AccountTask.message(status, "Radnja nije uspjela.", true);
                return null;
            }
            screen.setDisable(false);
            AccountTask.message(status, "", false);
            success.accept(result);
            return null;
        });
    }

    private static void fx(Callable<Void> action) throws Exception {
        var future = new FutureTask<>(action);
        Platform.runLater(future);
        try { future.get(30, TimeUnit.SECONDS); }
        finally { Session.clear(); }
    }

    private static void fx(org.junit.jupiter.api.function.Executable action) throws Exception {
        fx(() -> { assertDoesNotThrow(action); return null; });
    }
}
