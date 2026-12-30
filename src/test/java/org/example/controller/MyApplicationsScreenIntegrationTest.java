package org.example.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.StatusPrijave;
import org.example.model.StudentApplicationResult;
import org.example.model.User;
import org.example.service.ApplicationService;
import org.example.util.Session;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("integration")
class MyApplicationsScreenIntegrationTest {
    @Test void studentNavigationShowsStatusAndRefreshesPublishedResult() throws Exception {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
        try {
            var task = new FutureTask<Void>(() -> {
                checkScreen();
                return null;
            });
            Platform.runLater(task);
            task.get(30, TimeUnit.SECONDS);
        } finally {
            Session.clear();
            Platform.exit();
        }
    }

    private void checkScreen() throws Exception {
        var user = new User(3, "Test", "Student", "student", null, null, true);
        user.setId(3L);
        for (var role : List.of(Role.ADMIN, Role.KOMISIJA)) {
            Session.setCurrentUser(new AuthUser(user, role));
            Parent main = FXMLLoader.load(getClass().getResource("/view/main.fxml"));
            assertFalse(main.lookup("#myApplicationsItem").isVisible());
        }
        Session.setCurrentUser(new AuthUser(user, Role.STUDENT));
        var actor = Session.getCurrentUser();
        var date = LocalDateTime.of(2026, 12, 1, 9, 0);
        var pending = new StudentApplicationResult("Konkurs", "2026/2027", "Uspjeh", "P-41",
                date, StatusPrijave.BODOVANA, null);
        var published = new StudentApplicationResult("Konkurs", "2026/2027", "Uspjeh", "P-41",
                date, StatusPrijave.ODOBRENA, new StudentApplicationResult.PublishedList(
                        true, 2, date.plusDays(1), 1, new BigDecimal("75.25"), "OSTVARIO"));
        try (var services = mockConstruction(ApplicationService.class, (service, context) ->
                     when(service.myResults(actor)).thenReturn(List.of(pending)).thenReturn(List.of(published))
                             .thenReturn(List.of()));
             var tasks = mockStatic(AccountTask.class, invocation -> {
                 if (!invocation.getMethod().getName().equals("run")) return invocation.callRealMethod();
                 Callable<?> operation = invocation.getArgument(2);
                 Consumer<Object> success = invocation.getArgument(3);
                 success.accept(operation.call());
                 return null;
             })) {
            Parent root = FXMLLoader.load(getClass().getResource("/view/main.fxml"));
            ThemeManager.apply(new Scene(root, 800, 520));
            var item = (Button) root.lookup("#myApplicationsItem");
            assertTrue(item.isVisible());
            item.fire();
            root.applyCss();
            root.layout();
            assertTrue(hasLabel(root, "Bodovana"));
            assertTrue(hasLabel(root, "P-41"));
            assertTrue(hasLabel(root, "Rezultat još nije objavljen"));
            var refresh = (Button) root.lookup("#screen .button");
            refresh.fire();
            assertTrue(hasLabel(root, "Odobrena"));
            assertTrue(hasLabel(root, "Konačna rang-lista"));
            assertTrue(hasLabel(root, "Ostvareno pravo"));
            assertTrue(hasLabel(root, "Pozicija 1"));
            assertTrue(hasLabel(root, "75.25"));
            refresh.fire();
            assertTrue(hasLabel(root, "Još nemate prijava"));
            assertFalse(hasLabel(root, "P-41"));
        }
    }

    private boolean hasLabel(Parent root, String text) {
        return root.lookupAll(".label").stream().anyMatch(node ->
                node instanceof Label label && label.getText().contains(text));
    }
}
