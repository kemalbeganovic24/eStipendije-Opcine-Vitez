package org.example.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import javafx.util.converter.IntegerStringConverter;
import org.example.model.Student;
import org.example.service.StudentService;
import org.example.util.SceneNavigator;
import org.example.util.ThemeManager;

import java.io.IOException;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.stream.IntStream;

public class RegistrationController {

    @FXML private VBox registrationForm;
    @FXML private TextField firstName;
    @FXML private TextField lastName;
    @FXML private TextField username;
    @FXML private TextField email;
    @FXML private PasswordField password;
    @FXML private PasswordField confirmPassword;
    @FXML private TextField jmbg;
    @FXML private ComboBox<Integer> birthDay;
    @FXML private ComboBox<Month> birthMonth;
    @FXML private ComboBox<Integer> birthYear;
    @FXML private TextField address;
    @FXML private TextField town;
    @FXML private TextField municipality;
    @FXML private TextField phone;
    @FXML private Label status;
    @FXML private Button themeButton;

    private final StudentService students = new StudentService();
    private String lastSuggestion = "";

    @FXML
    private void initialize() {
        ThemeManager.configureToggle(themeButton);
        firstName.textProperty().addListener((observable, before, after) -> suggestUsername());
        lastName.textProperty().addListener((observable, before, after) -> suggestUsername());

        birthMonth.getItems().setAll(Month.values());
        birthMonth.setConverter(new StringConverter<>() {
            @Override
            public String toString(Month value) {
                return value == null ? "" : value.getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("bs-BA"));
            }

            @Override public Month fromString(String value) { return null; }
        });
        int currentYear = Year.now().getValue();
        birthYear.getItems().setAll(IntStream.rangeClosed(0, 120).mapToObj(age -> currentYear - age).toList());
        birthYear.setConverter(new IntegerStringConverter());
        birthYear.getEditor().setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().matches("[0-9]{0,4}") ? change : null));
        birthMonth.valueProperty().addListener((observable, before, after) -> refreshBirthDays());
        birthYear.getEditor().textProperty().addListener((observable, before, after) -> refreshBirthDays());
        refreshBirthDays();
    }

    private void suggestUsername() {
        String first = usernamePart(firstName.getText());
        String last = usernamePart(lastName.getText());
        String suggestion = first.isEmpty() || last.isEmpty() ? "" : first + "." + last;
        if (username.getText().isBlank() || username.getText().equals(lastSuggestion)) {
            username.setText(suggestion);
        }
        lastSuggestion = suggestion;
    }

    private String usernamePart(String name) {
        return Normalizer.normalize(name.toLowerCase(Locale.ROOT), Normalizer.Form.NFC)
                .replaceAll("[^\\p{L}\\p{M}0-9]+", "-")
                .replaceAll("^-|-$", "");
    }

    private void refreshBirthDays() {
        Month month = birthMonth.getValue();
        String year = birthYear.getEditor().getText();
        boolean leapYear = year.length() < 4 || Year.isLeap(Integer.parseInt(year));
        int days = month == null ? 31 : month.length(leapYear);
        if (birthDay.getItems().size() != days) {
            Integer selection = birthDay.getValue();
            birthDay.getItems().setAll(IntStream.rangeClosed(1, days).boxed().toList());
            birthDay.setValue(selection != null && selection <= days ? selection : null);
        }
    }

    private LocalDate selectedBirthDate() {
        Integer day = birthDay.getValue();
        Month month = birthMonth.getValue();
        String year = birthYear.getEditor().getText();
        if (day == null || month == null || year.length() != 4) {
            throw new IllegalArgumentException("Odaberite dan i mjesec te unesite četverocifrenu godinu rođenja.");
        }
        LocalDate date = LocalDate.of(Integer.parseInt(year), month, day);
        if (date.getYear() < 1000 || date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Unesite važeći datum rođenja.");
        }
        return date;
    }

    @FXML
    private void onRegister() {
        String secret = password.getText();
        if (!secret.equals(confirmPassword.getText())) {
            AccountTask.message(status, "Lozinke se ne podudaraju.", true);
            return;
        }
        LocalDate date;
        try {
            date = selectedBirthDate();
        } catch (DateTimeException exception) {
            AccountTask.message(status, "Unesite važeći datum rođenja.", true);
            return;
        } catch (IllegalArgumentException exception) {
            AccountTask.message(status, exception.getMessage(), true);
            return;
        }

        Student input = new Student(null, date, address.getText(), town.getText(), municipality.getText());
        input.setJmbg(jmbg.getText());
        input.setTelefon(phone.getText());
        String name = firstName.getText();
        String surname = lastName.getText();
        String login = username.getText();
        String mail = email.getText();
        AccountTask.runPublic(registrationForm, status, () -> {
            students.register(name, surname, login, mail, secret, input);
            return null;
        }, ignored -> {
            password.clear();
            confirmPassword.clear();
            try {
                LoginController controller = SceneNavigator.show("login.fxml", "Prijava");
                controller.showRegistered(login.strip());
            } catch (IOException exception) {
                AccountTask.message(status, "Račun je kreiran. Vratite se na prijavu.", false);
            }
        });
    }

    @FXML
    private void onBack() {
        try {
            SceneNavigator.show("login.fxml", "Prijava");
        } catch (IOException exception) {
            AccountTask.message(status, "Ekran za prijavu nije dostupan.", true);
        }
    }
}
