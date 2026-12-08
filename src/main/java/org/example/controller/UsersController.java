package org.example.controller;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.example.model.AuthUser;
import org.example.model.SessionUser;
import org.example.model.Role;
import org.example.service.KorisnikService;
import org.example.util.Session;
import org.example.util.ThemeManager;

public class UsersController {

    @FXML private VBox usersScreen;
    @FXML private TableView<AuthUser> usersTable;
    @FXML private TableColumn<AuthUser, String> nameColumn;
    @FXML private TableColumn<AuthUser, String> usernameColumn;
    @FXML private TableColumn<AuthUser, String> emailColumn;
    @FXML private TableColumn<AuthUser, String> roleColumn;
    @FXML private TableColumn<AuthUser, Boolean> statusColumn;
    @FXML private Label accountCount;
    @FXML private Button resetButton;
    @FXML private Button deactivateButton;
    @FXML private VBox createForm;
    @FXML private TextField firstName;
    @FXML private TextField lastName;
    @FXML private TextField username;
    @FXML private TextField email;
    @FXML private ComboBox<Role> role;
    @FXML private PasswordField initialPassword;
    @FXML private PasswordField initialConfirmation;
    @FXML private VBox resetForm;
    @FXML private Label resetTarget;
    @FXML private PasswordField newPassword;
    @FXML private PasswordField resetConfirmation;
    @FXML private Label status;

    private final KorisnikService service = new KorisnikService();

    @FXML
    private void initialize() {
        SessionUser actor = Session.getCurrentUser();
        if (actor == null || actor.role() != Role.ADMIN) {
            throw new SecurityException("Nemate pravo na ovu radnju.");
        }
        long actorId = actor.id();        nameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().fullName()));
        usernameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().user().getKorisnickoIme()));
        emailColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().user().getEmail()));
        roleColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().role().displayName()));
        statusColumn.setCellValueFactory(cell -> new ReadOnlyBooleanWrapper(cell.getValue().user().isAktivan()));
        statusColumn.setCellFactory(column -> new TableCell<>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(Boolean active, boolean empty) {
                super.updateItem(active, empty);
                if (empty || active == null) {
                    setGraphic(null);
                    return;
                }
                badge.getStyleClass().setAll("label", "badge", active ? "active" : "inactive");
                badge.setText(active ? "Aktivan" : "Deaktiviran");
                setGraphic(badge);
            }
        });
        nameColumn.setCellFactory(column -> textCell());
        usernameColumn.setCellFactory(column -> textCell());
        emailColumn.setCellFactory(column -> textCell());
        usersTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        accountCount.textProperty().bind(Bindings.createStringBinding(() -> {
            int count = usersTable.getItems().size();
            return count + (count == 1 ? " račun" : " računa");
        }, usersTable.getItems()));

        role.getItems().setAll(Role.KOMISIJA, Role.ADMIN);
        role.setConverter(new StringConverter<>() {
            @Override public String toString(Role value) { return value == null ? "" : value.displayName(); }
            @Override public Role fromString(String value) { return null; }
        });
        role.setValue(Role.KOMISIJA);

        var selection = usersTable.getSelectionModel().selectedItemProperty();
        resetButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> selection.get() == null || !selection.get().user().isAktivan(), selection));
        deactivateButton.disableProperty().bind(Bindings.createBooleanBinding(() -> {
            AuthUser selected = selection.get();
            return selected == null || !selected.user().isAktivan() || selected.user().getId() == actorId;
        }, selection));
        selection.addListener((observable, previous, selected) -> closeReset());
        onRefresh();
    }

    private TableCell<AuthUser, String> textCell() {
        return new TableCell<>() {
            private final Tooltip tooltip = new Tooltip();

            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty ? null : value);
                tooltip.setText(value);
                setTooltip(empty || value == null ? null : tooltip);
            }
        };
    }

    @FXML
    private void onRefresh() {
        AccountTask.run(usersScreen, status, service::listUsers, accounts -> usersTable.getItems().setAll(accounts));
    }

    @FXML
    private void onAdd() {
        closeReset();
        AccountTask.message(status, "", false);
        setOpen(createForm, true);
        firstName.requestFocus();
    }

    @FXML
    private void onCancelCreate() {
        initialPassword.clear();
        initialConfirmation.clear();
        setOpen(createForm, false);
    }

    @FXML
    private void onCreate() {
        String secret = initialPassword.getText();
        if (!secret.equals(initialConfirmation.getText())) {
            AccountTask.message(status, "Lozinke se ne podudaraju.", true);
            return;
        }
        String name = firstName.getText();
        String surname = lastName.getText();
        String login = username.getText();
        String mail = email.getText();
        Role chosenRole = role.getValue();
        AccountTask.run(usersScreen, status, () -> {
            service.createStaff(name, surname, login, mail, secret, chosenRole);
            return null;
        }, ignored -> {
            onCancelCreate();
            firstName.clear();
            lastName.clear();
            username.clear();
            email.clear();
            role.setValue(Role.KOMISIJA);
            refreshAfterChange("Korisnički račun je kreiran.");
        });
    }

    @FXML
    private void onReset() {
        AuthUser selected = usersTable.getSelectionModel().getSelectedItem();
        onCancelCreate();
        AccountTask.message(status, "", false);
        resetTarget.setText("Nova lozinka za " + selected.user().getKorisnickoIme());
        setOpen(resetForm, true);
        newPassword.requestFocus();
    }

    @FXML
    private void closeReset() {
        newPassword.clear();
        resetConfirmation.clear();
        setOpen(resetForm, false);
    }

    @FXML
    private void onSaveReset() {
        long id = usersTable.getSelectionModel().getSelectedItem().user().getId();
        String secret = newPassword.getText();
        if (!secret.equals(resetConfirmation.getText())) {
            AccountTask.message(status, "Lozinke se ne podudaraju.", true);
            return;
        }
        AccountTask.run(usersScreen, status, () -> {
            service.resetPassword(id, secret);
            return null;
        }, ignored -> {
            closeReset();
            AccountTask.success(status, "Lozinka je resetirana.");
        });
    }

    @FXML
    private void onDeactivate() {
        AuthUser selected = usersTable.getSelectionModel().getSelectedItem();
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Deaktivirati račun „" + selected.user().getKorisnickoIme() + "”?",
                ButtonType.OK, ButtonType.CANCEL);
        confirmation.initOwner(usersScreen.getScene().getWindow());
        confirmation.setTitle("Deaktivacija računa");
        confirmation.setHeaderText(null);
        ThemeManager.apply(confirmation.getDialogPane());
        ((Button) confirmation.getDialogPane().lookupButton(ButtonType.OK)).setText("Deaktiviraj");
        confirmation.getDialogPane().lookupButton(ButtonType.OK).getStyleClass().add("danger");
        ((Button) confirmation.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Odustani");
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        AccountTask.run(usersScreen, status, () -> {
            service.deactivate(selected.user().getId());
            return null;
        }, ignored -> refreshAfterChange("Korisnički račun je deaktiviran."));
    }

    private void refreshAfterChange(String message) {
        AccountTask.run(usersScreen, status, service::listUsers, accounts -> {
            usersTable.getItems().setAll(accounts);
            AccountTask.success(status, message);
        });
    }

    private void setOpen(VBox form, boolean open) {
        form.setVisible(open);
        form.setManaged(open);
    }
}
