package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import org.example.dao.TieBreakDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.service.Authorization;
import org.example.service.TieBreakService;

import java.util.function.Function;

/** Pregled pravila izjednačenja po konkursu (samo čitanje). */
public final class TieBreakRulesController {
    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Label info;
    @FXML private ComboBox<TieBreakDao.Competition> competitionFilter;
    @FXML private TableView<TieBreakDao.Rule> table;
    @FXML private TableColumn<TieBreakDao.Rule, String> categoryColumn;
    @FXML private TableColumn<TieBreakDao.Rule, String> priorityColumn;
    @FXML private TableColumn<TieBreakDao.Rule, String> ruleColumn;

    private final TieBreakService service = new TieBreakService();
    private SessionUser owner;

    @FXML private void initialize() {
        owner = Authorization.require(Role.ADMIN, Role.KOMISIJA);
        competitionFilter.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(TieBreakDao.Competition value) {
                return value == null ? "" : value.name();
            }

            @Override public TieBreakDao.Competition fromString(String text) {
                return null;
            }
        });
        column(categoryColumn, row -> row.category() == null ? "Sve kategorije (zadano za konkurs)" : row.category());
        column(priorityColumn, row -> Integer.toString(row.priority()));
        column(ruleColumn, row -> label(row.rule()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        competitionFilter.setOnAction(event -> loadRules());
        AccountTask.run(screen, statusMessage, () -> service.competitions(owner), competitions -> {
            competitionFilter.getItems().setAll(competitions);
            if (!competitions.isEmpty()) competitionFilter.getSelectionModel().selectFirst();
            loadRules();
        });
    }

    private static void column(TableColumn<TieBreakDao.Rule, String> column, Function<TieBreakDao.Rule, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
    }

    static String label(String rule) {
        return switch (rule) {
            case "VISI_PROSJEK" -> "Viši prosjek ocjena";
            case "NIZI_PRIHOD_PO_CLANU" -> "Niži prihod po članu domaćinstva";
            case "VISA_GODINA_STUDIJA" -> "Viša godina studija";
            case "RANIJE_VRIJEME_PRIJAVE" -> "Ranije vrijeme podnošenja prijave";
            default -> rule;
        };
    }

    private void loadRules() {
        var competition = competitionFilter.getValue();
        if (competition == null) {
            table.getItems().clear();
            info.setText("Nema konkursa.");
            return;
        }
        AccountTask.run(screen, statusMessage, () -> service.rules(owner, competition.id()), rules -> {
            table.getItems().setAll(rules);
            info.setText(rules.isEmpty()
                    ? "Za ovaj konkurs nisu postavljena pravila. Pri izjednačenju se primjenjuje zadani redoslijed: "
                    + "viši prosjek, niži prihod po članu, viša godina studija, ranije vrijeme prijave."
                    : "Pravila se primjenjuju redom po prioritetu kad dvije prijave imaju isti broj bodova.");
        });
    }
}
