package org.example.controller;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.example.dao.ContractViewDao;
import org.example.dao.PaymentDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusIsplate;
import org.example.model.StatusUgovora;
import org.example.service.Authorization;
import org.example.service.ContractService;
import org.example.service.PaymentService;
import org.example.util.DateTimes;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.function.Function;

/** Evidencija isplata po ratama (samo administrator). */
public final class PaymentsController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy.");

    @FXML private VBox screen;
    @FXML private Label statusMessage;
    @FXML private Label count;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<PaymentDao.Row> table;
    @FXML private TableColumn<PaymentDao.Row, String> contractColumn;
    @FXML private TableColumn<PaymentDao.Row, String> studentColumn;
    @FXML private TableColumn<PaymentDao.Row, String> numberColumn;
    @FXML private TableColumn<PaymentDao.Row, String> amountColumn;
    @FXML private TableColumn<PaymentDao.Row, String> plannedColumn;
    @FXML private TableColumn<PaymentDao.Row, String> statusColumn;
    @FXML private TableColumn<PaymentDao.Row, String> paidColumn;
    @FXML private TableColumn<PaymentDao.Row, String> referenceColumn;
    @FXML private Button paidButton;
    @FXML private Button cancelButton;

    private final PaymentService payments = new PaymentService();
    private final ContractService contracts = new ContractService();
    private SessionUser owner;
    private List<PaymentDao.Row> all = List.of();
    private List<ContractViewDao.Row> signedContracts = List.of();

    @FXML private void initialize() {
        owner = Authorization.require(Role.ADMIN);
        statusFilter.getItems().addAll("Sve rate", "Planirana", "Dospjela", "Isplaćena", "Otkazana");
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.setOnAction(event -> applyFilter());
        col(contractColumn, PaymentDao.Row::contractNumber);
        col(studentColumn, PaymentDao.Row::student);
        col(numberColumn, row -> Integer.toString(row.number()));
        col(amountColumn, row -> ContractLabels.money(row.amount()));
        col(plannedColumn, row -> row.planned().format(DATE));
        col(statusColumn, row -> ContractLabels.payment(row.status(), row.planned()));
        col(paidColumn, row -> row.paidAt() == null ? "—" : DateTimes.formatDateTime(row.paidAt()));
        col(referenceColumn, row -> row.reference() == null ? "—" : row.reference());
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().selectedItemProperty().addListener((o, a, row) -> updateButtons(row));
        updateButtons(null);
        refresh();
    }

    private static void col(TableColumn<PaymentDao.Row, String> column, Function<PaymentDao.Row, String> value) {
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
    }

    private void updateButtons(PaymentDao.Row row) {
        boolean open = row != null && (row.status() == StatusIsplate.PLANIRANA || row.status() == StatusIsplate.DOSPJELA);
        paidButton.setDisable(!open);
        cancelButton.setDisable(!open);
    }

    @FXML private void onRefresh() { refresh(); }

    private void refresh() {
        AccountTask.run(screen, statusMessage, () -> new Object[] {payments.payments(owner), contracts.contracts(owner)},
                data -> {
                    @SuppressWarnings("unchecked") var rows = (List<PaymentDao.Row>) data[0];
                    @SuppressWarnings("unchecked") var contractRows = (List<ContractViewDao.Row>) data[1];
                    all = rows;
                    signedContracts = contractRows.stream()
                            .filter(c -> c.status() == StatusUgovora.POTPISAN || c.status() == StatusUgovora.AKTIVAN)
                            .toList();
                    applyFilter();
                });
    }

    private void applyFilter() {
        int index = statusFilter.getSelectionModel().getSelectedIndex();
        Long keep = table.getSelectionModel().getSelectedItem() == null ? null
                : table.getSelectionModel().getSelectedItem().id();
        var rows = all.stream().filter(row -> index <= 0
                || ContractLabels.payment(row.status(), row.planned()).equals(statusFilter.getValue())).toList();
        table.getItems().setAll(rows);
        count.setText(rows.size() + " od " + all.size());
        if (keep != null) {
            rows.stream().filter(row -> row.id() == keep).findFirst()
                    .ifPresent(row -> table.getSelectionModel().select(row));
        }
        updateButtons(table.getSelectionModel().getSelectedItem());
    }

    @FXML private void onSchedule() {
        Set<Long> withSchedule = all.stream().map(PaymentDao.Row::contractId).collect(Collectors.toSet());
        var available = signedContracts.stream().filter(c -> !withSchedule.contains(c.id())).toList();
        if (available.isEmpty()) {
            AccountTask.message(statusMessage,
                    "Nema potpisanih ili aktivnih ugovora bez rasporeda rata.", true);
            return;
        }
        ComboBox<ContractViewDao.Row> contract = new ComboBox<>();
        contract.getItems().setAll(available);
        contract.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(ContractViewDao.Row row) {
                return row == null ? "" : row.number() + " · " + row.student() + " (" + row.installments() + " rata)";
            }

            @Override public ContractViewDao.Row fromString(String text) {
                return null;
            }
        });
        contract.getSelectionModel().selectFirst();
        contract.setMaxWidth(Double.MAX_VALUE);
        DatePicker first = new DatePicker(LocalDate.now().plusMonths(1).withDayOfMonth(1));
        VBox form = new VBox(8, new Label("Ugovor"), contract, new Label("Datum prve rate"), first,
                new Label("Rate se prave mjesečno, u iznosu iz ugovora."));
        record Plan(ContractViewDao.Row contract, LocalDate first) {}
        FormDialog.show(screen.getScene().getWindow(), "Raspored rata", form, 0, () -> {
            if (contract.getValue() == null) throw new IllegalArgumentException("Odaberite ugovor.");
            return new Plan(contract.getValue(), first.getValue());
        }, plan -> payments.generateSchedule(owner, plan.contract().id(), plan.first()), this::refresh);
    }

    @FXML private void onPaid() {
        var row = table.getSelectionModel().getSelectedItem();
        if (row == null) return;
        TextField reference = new TextField();
        reference.setPromptText("npr. broj naloga ili potvrde o uplati");
        VBox form = new VBox(8, new Label("Rata " + row.number() + " za " + row.student() + " ("
                + ContractLabels.money(row.amount()) + ")"), new Label("Referenca transakcije"), reference);
        FormDialog.show(screen.getScene().getWindow(), "Isplata rate", form, 0, reference::getText,
                text -> payments.markPaid(owner, row.id(), text), this::refresh);
    }

    @FXML private void onCancel() {
        var row = table.getSelectionModel().getSelectedItem();
        if (row == null) return;
        var confirm = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION,
                "Otkazati ratu " + row.number() + " ugovora " + row.contractNumber() + "?",
                javafx.scene.control.ButtonType.OK, javafx.scene.control.ButtonType.CANCEL);
        confirm.initOwner(screen.getScene().getWindow());
        if (confirm.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL) != javafx.scene.control.ButtonType.OK) {
            return;
        }
        AccountTask.run(screen, statusMessage, () -> {
            payments.cancel(owner, row.id());
            return null;
        }, ignored -> refresh());
    }
}
