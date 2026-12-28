package org.example.controller;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.VrstaRacuna;
import org.example.util.DatabaseConfig;
import org.example.util.SceneNavigator;
import org.example.util.Session;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.time.Month;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
@EnabledIfSystemProperty(named = "estipendija.test.accounts", matches = "true")
class AccountScreensIntegrationTest {

    private static Stage stage;

    @BeforeAll
    static void startJavaFx() throws Exception {
        assertEquals("127.0.0.1", DatabaseConfig.getHost(), "Test zahtijeva lokalnu bazu s demo podacima.");
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> Platform.setImplicitExit(false));
        fx(() -> {
            stage = new Stage();
            SceneNavigator.init(stage);
            SceneNavigator.show("login.fxml", "Prijava");
            return null;
        });
    }

    @AfterAll
    static void stopJavaFx() {
        Session.clear();
        if (stage != null) {
            Platform.exit();
        }
    }

    @Test
    void registersStudentEditsProfileAndOpensAdminUsers() throws Exception {
        fx(() -> {
            login("", "");
            assertEquals("Unesite korisničko ime.", ((Label) lookup("errorLabel")).getText());
            login("demo", " ");
            assertEquals("Unesite lozinku.", ((Label) lookup("errorLabel")).getText());
            button("Registracija studenta").fire();
            TextField username = (TextField) lookup("username");
            assertEquals("ime.prezime", username.getPromptText());
            type("firstName", "  Šejla  ");
            type("lastName", "Čović Kovač");
            assertEquals("šejla.čović-kovač", username.getText());
            type("firstName", "ŠEJLA-MERI");
            assertEquals("šejla-meri.čović-kovač", username.getText());
            type("username", "test.02.fx");
            type("firstName", "Demo");
            type("lastName", "JavaFX");
            assertEquals("test.02.fx", username.getText());
            assertBackground("registrationForm", ".card", "#ffffff");
            ((Button) lookup("themeButton")).fire();
            assertBackground("registrationForm", ".card", "#192639");
            assertEquals("test.02.fx", username.getText());
            type("email", "test.02.fx@example.invalid");
            type("password", "Test-JavaFX-02");
            type("confirmPassword", "Test-JavaFX-02");
            type("jmbg", "0405002990008");
            selectMonth(Month.FEBRUARY);
            ComboBox<Integer> year = birthNumber("birthYear");
            ComboBox<Integer> day = birthNumber("birthDay");
            year.getEditor().setText("2000");
            assertTrue(day.getItems().contains(29));
            day.setValue(29);
            year.getEditor().setText("2001");
            assertFalse(day.getItems().contains(29));
            assertNull(day.getValue());
            button("Kreiraj račun").fire();
            assertTrue(((Label) lookup("status")).getText().contains("godinu rođenja"));
            selectMonth(Month.MAY);
            year.getEditor().setText("2002");
            day.setValue(4);
            type("address", "Testna ulica 3");
            type("town", "Vitez");
            type("municipality", "Vitez");
            return null;
        });
        checkRegistrationError("firstName", "Demo1", "Ime");
        checkRegistrationError("lastName", "123", "Prezime");
        checkRegistrationError("username", "...", "Korisničko ime");
        checkRegistrationError("email", "test..fx@example.ba", "e-mail");
        checkRegistrationError("confirmPassword", "druga", "ne podudaraju");
        checkRegistrationError("jmbg", "0405002990007", "Kontrolna cifra");
        checkRegistrationError("address", " ", "Adresa");
        checkRegistrationError("town", "123", "Mjesto");
        checkRegistrationError("municipality", "---", "Općina");
        checkRegistrationError("phone", "061abc123", "Telefon");
        fx(() -> {
            type("phone", "+387 61 123 456");
            button("Kreiraj račun").fire();
            return null;
        });
        waitFor(() -> lookup("errorLabel") instanceof Label label && label.getText().contains("Račun je kreiran"));
        fx(() -> {
            assertEquals("test.02.fx", ((TextField) lookup("usernameField")).getText());
            login("test.02.fx", "Test-JavaFX-02");
            return null;
        });
        waitFor(() -> lookup("profileItem") != null);
        fx(() -> {
            assertFalse(lookup("usersItem").isVisible());
            assertTrue(lookup("candidateItem").isVisible());
            ((Button) lookup("profileItem")).fire();
            return null;
        });
        waitFor(() -> lookup("openCandidate") != null);
        fx(() -> {
            type("newPassword", "abc");
            type("confirmPassword", "abcd");
            button("Promijeni lozinku").fire();
            assertTrue(((Label) lookup("passwordStatus")).getText().contains("ne podudaraju"));
            type("confirmPassword", "abc");
            button("Promijeni lozinku").fire();
            return null;
        });
        waitFor(() -> ((Label) lookup("passwordStatus")).getText().contains("najmanje 8"));
        fx(() -> {
            ((Button) lookup("openCandidate")).fire();
            return null;
        });
        waitFor(() -> lookup("studentForm") != null && lookup("studentForm").isVisible());
        fx(() -> {
            assertTrue(lookup("identity").isVisible());
            assertFalse(lookup("newIdentity").isVisible());
            type("town", "Promjena");
            type("average", "8,251");
            button("Sačuvaj profil").fire();
            assertTrue(((Label) lookup("studentStatus")).getText().contains("prosjek"));
            button("Poništi izmjene").fire();
            assertEquals("Vitez", ((TextField) lookup("town")).getText());
            type("average", "8,25");
            type("account", "123-456-78901234-28");
            ((ChoiceBox<?>) lookup("year")).getSelectionModel().select(3);
            ((ChoiceBox<?>) lookup("accountType")).getSelectionModel().select(VrstaRacuna.DOMACI.ordinal() + 1);
            button("Sačuvaj profil").fire();
            return null;
        });
        waitFor(() -> "Studentski profil je sačuvan.".equals(((Label) lookup("studentStatus")).getText()));
        fx(() -> {
            assertEquals("8.25", ((TextField) lookup("average")).getText());
            assertEquals("1234567890123428", ((TextField) lookup("account")).getText());
            assertEquals(3, ((ChoiceBox<?>) lookup("year")).getValue());
            assertEquals("04.05.2002.", ((Label) lookup("profileBirthDate")).getText());
            button("Odjava").fire();
            login("demo.admin", "Test123!Demo");
            return null;
        });
        waitFor(() -> lookup("usersItem") != null && lookup("usersItem").isVisible());
        fx(() -> {
            assertFalse(lookup("candidateItem").isVisible());
            ((Button) lookup("usersItem")).fire();
            return null;
        });
        waitFor(() -> lookup("usersTable") instanceof TableView<?> table && !table.getItems().isEmpty());
        fx(() -> {
            assertBackground("usersTable", null, "#192639");
            ((Button) lookup("themeButton")).fire();
            assertBackground("usersTable", null, "#ffffff");
            button("Novi korisnik").fire();
            assertTrue(lookup("createForm").isVisible());
            type("firstName", "Demo");
            type("lastName", "Komisija JavaFX");
            type("username", "test.02.fx.komisija");
            type("email", "test.02.fx.komisija@example.invalid");
            type("initialPassword", "Test-JavaFX-02");
            type("initialConfirmation", "Test-JavaFX-02");
            button("Kreiraj račun").fire();
            return null;
        });
        waitFor(() -> "Korisnički račun je kreiran.".equals(((Label) lookup("status")).getText()));
        fx(() -> {
            TableView<?> table = (TableView<?>) lookup("usersTable");
            for (int index = 0; index < table.getItems().size(); index++) {
                AuthUser row = (AuthUser) table.getItems().get(index);
                if ("test.02.fx.komisija".equals(row.user().getKorisnickoIme())) {
                    assertEquals(Role.KOMISIJA, row.role());
                    table.getSelectionModel().select(index);
                    break;
                }
            }
            assertNotNull(table.getSelectionModel().getSelectedItem());
            ((Button) lookup("resetButton")).fire();
            type("newPassword", "Test-JavaFX-Reset-02");
            type("resetConfirmation", "Test-JavaFX-Reset-02");
            button("Sačuvaj lozinku").fire();
            return null;
        });
        waitFor(() -> "Lozinka je resetirana.".equals(((Label) lookup("status")).getText()));
    }

    private static void checkRegistrationError(String field, String invalid, String expected) throws Exception {
        String previous = fx(() -> {
            String value = ((TextField) lookup(field)).getText();
            type(field, invalid);
            button("Kreiraj račun").fire();
            return value;
        });
        waitFor(() -> lookup("status") instanceof Label label && label.isVisible()
                && label.getStyleClass().contains("error") && label.getText().contains(expected));
        fx(() -> {
            type(field, previous);
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<Integer> birthNumber(String field) {
        return (ComboBox<Integer>) lookup(field);
    }

    @SuppressWarnings("unchecked")
    private static void selectMonth(Month month) {
        ((ComboBox<Month>) lookup("birthMonth")).setValue(month);
    }

    private static void assertBackground(String id, String selector, String hex) {
        stage.getScene().getRoot().applyCss();
        Node root = lookup(id);
        Region region = (Region) (selector == null ? root : root.lookup(selector));
        assertEquals(Color.web(hex), region.getBackground().getFills().getFirst().getFill());
    }

    private static void login(String login, String password) {
        type("usernameField", login);
        type("passwordField", password);
        ((Button) lookup("loginButton")).fire();
    }

    private static void type(String id, String value) {
        Node field = lookup(id);
        assertNotNull(field, id);
        ((TextField) field).setText(value);
    }

    private static Node lookup(String id) {
        return stage.getScene().lookup("#" + id);
    }

    private static Button button(String text) {
        return stage.getScene().getRoot().lookupAll(".button").stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .filter(button -> text.equals(button.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Dugme nedostaje: " + text));
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    private static void waitFor(Callable<Boolean> predicate) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        do {
            if (fx(predicate)) {
                return;
            }
            Thread.sleep(40);
        } while (System.nanoTime() < deadline);
        Node status = fx(() -> {
            Node node = lookup("status");
            return node == null ? lookup("navigationStatus") : node;
        });
        fail("Ekran nije završio operaciju. " + (status instanceof Label label ? fx(label::getText) : ""));
    }
}
