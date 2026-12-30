package org.example.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusPrijave;
import org.example.model.StudentApplicationResult;
import org.example.service.ApplicationService;
import org.example.service.Authorization;
import org.example.util.DateTimes;

public final class MyApplicationsController {
    @FXML private VBox screen;
    @FXML private VBox applications;
    @FXML private Label statusMessage;

    private final ApplicationService service = new ApplicationService();
    private SessionUser owner;

    @FXML private void initialize() {
        owner = Authorization.require(Role.STUDENT);
        refresh();
    }

    @FXML private void refresh() {
        applications.getChildren().clear();
        AccountTask.run(screen, statusMessage, () -> service.myResults(owner), rows -> {
            if (rows.isEmpty()) {
                applications.getChildren().add(label("Još nemate prijava na konkurs.", "secondary"));
            } else {
                rows.forEach(row -> applications.getChildren().add(card(row)));
            }
        });
    }

    private static VBox card(StudentApplicationResult row) {
        var title = label(row.competition() + " (" + row.academicYear() + ")", "title");
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        var status = label(AssignedApplicationLabels.application(row.status()), "badge");
        status.setMinWidth(Label.USE_PREF_SIZE);
        var card = new VBox(8, new HBox(12, title, status), label(row.category(), "section-title"));
        card.getStyleClass().add("card");
        if (row.protocol() != null) {
            card.getChildren().add(label("Broj protokola " + row.protocol()
                    + "   ·   Zaprimljena " + DateTimes.formatDateTime(row.receivedAt()), "secondary"));
        }

        if (row.status() == StatusPrijave.DRAFT) {
            card.getChildren().add(label("Prijava još nije podnesena.", "secondary"));
        } else if (row.status() == StatusPrijave.DOPUNA_TRAZENA) {
            card.getChildren().add(label("Zahtjev za dopunu pogledajte na ekranu „Prijava na konkurs“.", "field-label"));
        }

        var list = row.list();
        if (list != null) {
            String type = list.finalList() ? "Konačna" : "Preliminarna";
            String result = list.position() == null ? "Prijava nije na ovoj rang-listi."
                    : AppealLabels.item(list.scholarshipStatus()) + "   ·   Pozicija " + list.position()
                    + "   ·   Bodovi " + list.total().toPlainString();
            var details = new VBox(5, label(type + " rang-lista, verzija " + list.version()
                    + "   ·   Objavljena " + DateTimes.formatDateTime(list.publishedAt()), "secondary"),
                    label(result, "section-title"));
            details.getStyleClass().add("details");
            card.getChildren().add(details);
        } else if (row.status() != StatusPrijave.DRAFT && row.status() != StatusPrijave.POVUCENA) {
            card.getChildren().add(label("Rezultat još nije objavljen.", "secondary"));
        }
        return card;
    }

    private static Label label(String text, String style) {
        var label = new Label(text);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        return label;
    }
}
