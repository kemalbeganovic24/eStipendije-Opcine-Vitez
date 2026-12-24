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
import org.example.model.AuthUser;
import org.example.model.Konkurs;
import org.example.model.Role;
import org.example.model.StatusKonkursa;
import org.example.model.User;
import org.example.service.KonkursService;
import org.example.util.Session;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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
        }); var tasks = synchronousTasks()) {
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
        }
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
