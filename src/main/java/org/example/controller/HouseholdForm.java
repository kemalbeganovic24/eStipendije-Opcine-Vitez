package org.example.controller;

import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.example.controller.KonkursForms.Choice;
import org.example.model.HouseholdMember;
import org.example.model.HouseholdMember.Income;
import org.example.model.HouseholdMember.IncomeType;
import org.example.model.HouseholdMember.MemberStatus;
import org.example.model.HouseholdMember.Relation;
import org.example.service.DraftRules;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.example.controller.KonkursForms.field;

/** Polja jednog člana kućne liste i njegovih izvora primanja. */
final class HouseholdForm extends VBox {
    private final long key;
    private final boolean applicant;
    private final TextField name = new TextField();
    private final TextField birthYear = new TextField();
    private final ComboBox<Choice<Relation>> relation;
    private final ComboBox<Choice<MemberStatus>> status;
    private final VBox incomes = new VBox(8);

    private final Runnable incomeChanged;

    HouseholdForm(HouseholdMember member, Runnable remove, Runnable incomeChanged) {
        super(10);
        this.incomeChanged = incomeChanged;
        key = member.key();
        applicant = member.applicant();
        getStyleClass().add("card");
        name.setText(member.name());
        name.setPromptText("Ime i prezime");
        name.setEditable(!applicant);
        birthYear.setText(member.birthYear() == 0 ? "" : String.valueOf(member.birthYear()));
        birthYear.setPromptText("GGGG");
        birthYear.setEditable(!applicant);
        relation = choice(Arrays.stream(Relation.values()).filter(r -> applicant == (r == Relation.STUDENT)).toList(),
                member.relation());
        relation.setDisable(applicant);
        status = choice(List.of(MemberStatus.values()), member.status());

        Label title = new Label(applicant ? "Podnosilac prijave" : "Član domaćinstva");
        title.getStyleClass().add("section-title");
        HBox header = new HBox(8, title, spacer());
        header.setAlignment(Pos.CENTER_LEFT);
        if (!applicant) {
            Button delete = new Button("Ukloni člana");
            delete.getStyleClass().add("danger");
            delete.setOnAction(event -> remove.run());
            header.getChildren().add(delete);
        }
        Button add = new Button("Dodaj primanje");
        add.disableProperty().bind(Bindings.isNotEmpty(incomes.getChildren()));
        add.visibleProperty().bind(add.disabledProperty().not());
        add.managedProperty().bind(add.visibleProperty());
        add.setOnAction(event -> {
            var row = new IncomeRow(null);
            incomes.getChildren().add(row);
            incomeChanged.run();
            row.type.requestFocus();
        });
        for (Income income : member.incomes()) {
            incomes.getChildren().add(new IncomeRow(income));
        }
        getChildren().addAll(header, row(field("Ime i prezime *", name), field("Godina rođenja *", birthYear)),
                row(field("Srodstvo *", relation), field("Status *", status)), incomes, add);
    }

    HouseholdMember read() {
        if (birthYear.getText() == null || !birthYear.getText().strip().matches("[0-9]{4}")) {
            throw new IllegalArgumentException("Unesite četverocifrenu godinu rođenja svakog člana.");
        }
        return new HouseholdMember(key, name.getText().strip(), value(relation), Integer.parseInt(birthYear.getText().strip()),
                value(status), applicant, incomes.getChildren().stream().map(node -> ((IncomeRow) node).read()).toList());
    }

    long key() {
        return key;
    }

    BigDecimal monthlyIncome() {
        BigDecimal total = BigDecimal.ZERO;
        for (var node : incomes.getChildren()) {
            var amount = ((IncomeRow) node).read().amount();
            if (amount != null) total = total.add(amount);
        }
        return total;
    }

    private final class IncomeRow extends HBox {
        private final ComboBox<Choice<IncomeType>> type;
        private final String originalDescription;
        private final TextField amount = new TextField();

        IncomeRow(Income income) {
            super(8);
            setAlignment(Pos.BOTTOM_LEFT);
            getStyleClass().add("details");
            type = choice(List.of(IncomeType.values()), income == null ? null : income.type());
            amount.setPromptText("0,00");
            originalDescription = income == null ? null : income.description();
            if (income != null) {
                amount.setText(income.amount().toPlainString().replace('.', ','));
            }
            amount.textProperty().addListener((obs, old, next) -> incomeChanged.run());
            Button delete = new Button("Ukloni");
            delete.setAccessibleText("Ukloni primanje");
            delete.getStyleClass().add("danger");
            delete.setOnAction(event -> {
                incomes.getChildren().remove(this);
                incomeChanged.run();
            });
            HBox fields = row(field("Vrsta primanja *", type), field("Mjesečni iznos (KM) *", amount));
            HBox.setHgrow(fields, Priority.ALWAYS);
            getChildren().addAll(fields, delete);
        }

        Income read() {
            return new Income(value(type), originalDescription, DraftRules.decimal(amount.getText(), "Iznos"));
        }
    }

    private static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    private static HBox row(Region first, Region second) {
        for (Region region : List.of(first, second)) {
            region.setPrefWidth(1);
            HBox.setHgrow(region, Priority.ALWAYS);
        }
        return new HBox(12, first, second);
    }

    private static <T extends Enum<T>> ComboBox<Choice<T>> choice(List<T> values, T selected) {
        ComboBox<Choice<T>> box = new ComboBox<>();
        box.setMaxWidth(Double.MAX_VALUE);
        box.setPromptText("Odaberite");
        for (T value : values) {
            String label = switch (value.name()) {
                case "SUPRUZNIK" -> "Supružnik";
                case "DJED_NANA" -> "Djed ili nana";
                case "STUDENT_UCENIK" -> "Student ili učenik";
                case "SOCIJALNA_POMOC" -> "Socijalna pomoć";
                default -> value.name().substring(0, 1) + value.name().substring(1).toLowerCase(java.util.Locale.ROOT);
            };
            Choice<T> item = new Choice<>(label, value);
            box.getItems().add(item);
            if (value == selected) {
                box.setValue(item);
            }
        }
        return box;
    }

    private static <T> T value(ComboBox<Choice<T>> box) {
        return box.getValue() == null ? null : box.getValue().value();
    }
}
