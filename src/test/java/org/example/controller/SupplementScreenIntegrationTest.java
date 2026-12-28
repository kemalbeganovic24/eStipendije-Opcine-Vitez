package org.example.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TitledPane;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SupplementRequest;
import org.example.model.User;
import org.example.service.ApplicationService;
import org.example.util.DateTimes;
import org.example.util.Session;
import org.example.util.ThemeManager;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("integration")
class SupplementScreenIntegrationTest {

    @Test
    void studentSeesRequestsEvenWhenNoCompetitionIsOpen() throws Exception {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
        try {
            FutureTask<Void> task = new FutureTask<>(() -> {
                User user = new User(3, "Test", "Student", "test.student", null, null, true);
                user.setId(3L);
                Session.setCurrentUser(new AuthUser(user, Role.STUDENT));
                var actor = Session.getCurrentUser();
                var active = new SupplementRequest(1, 10, "Zatvoren konkurs", "P-1",
                        "Potvrda", "potvrda.pdf", 1, "Nova ovjera", DateTimes.nowUtc().plusDays(1), DateTimes.nowUtc());
                var expired = new SupplementRequest(2, 20, "Drugi konkurs", "P-2",
                        "Izjava", "izjava.pdf", 2, "Čitljivija kopija", DateTimes.nowUtc().minusDays(1), DateTimes.nowUtc());
                try (var services = mockConstruction(ApplicationService.class, (service, ctx) -> {
                         when(service.available(actor)).thenReturn(List.of());
                         when(service.supplementRequests(actor)).thenReturn(List.of(active, expired));
                     });
                     var tasks = mockStatic(AccountTask.class, invocation -> {
                         if (!invocation.getMethod().getName().equals("run")) return invocation.callRealMethod();
                         Callable<?> operation = invocation.getArgument(2);
                         Consumer<Object> success = invocation.getArgument(3);
                         success.accept(operation.call());
                         return null;
                     })) {
                    var loader = new FXMLLoader(getClass().getResource("/view/application.fxml"));
                    Parent root = loader.load();
                    ThemeManager.apply(new Scene(root, 840, 600));
                    root.applyCss();
                    root.layout();
                    var pane = (TitledPane) loader.getNamespace().get("supplementPane");
                    assertEquals("Zahtjevi za dopunu (2)", pane.getText());
                    assertTrue(pane.isExpanded());
                    var content = (Parent) loader.getNamespace().get("supplementRequests");
                    var buttons = content.lookupAll(".button").stream()
                            .filter(node -> node instanceof Button button && button.getText().equals("Dostavi zamjenski PDF"))
                            .map(Button.class::cast).toList();
                    assertEquals(2, buttons.size());
                    assertEquals(1, buttons.stream().filter(Button::isDisabled).count());
                } finally {
                    Session.clear();
                }
                return null;
            });
            Platform.runLater(task);
            task.get(30, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }
}
