package org.example.controller;

import javafx.fxml.FXML;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.example.model.SessionUser;
import org.example.model.CiklusStudija;
import org.example.model.Role;
import org.example.model.Student;
import org.example.model.VrstaRacuna;
import org.example.service.KorisnikService;
import org.example.service.StudentService;
import org.example.util.Session;
import org.example.util.SceneNavigator;
import java.io.IOException;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

public class ProfileController {

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu.");

    @FXML private Label fullName;
    @FXML private Label username;
    @FXML private Label email;
    @FXML private Label role;
    @FXML private VBox studentSection;
    @FXML private VBox studentForm;
    @FXML private Label studentStatus;
    @FXML private Label profileJmbg;
    @FXML private Label profileBirthDate;
    @FXML private TextField parentName;
    @FXML private TextField address;
    @FXML private TextField town;
    @FXML private TextField municipality;
    @FXML private TextField phone;
    @FXML private TextField university;
    @FXML private TextField faculty;
    @FXML private TextField program;
    @FXML private ChoiceBox<CiklusStudija> cycle;
    @FXML private ChoiceBox<Integer> year;
    @FXML private TextField index;
    @FXML private TextField average;
    @FXML private ChoiceBox<VrstaRacuna> accountType;
    @FXML private TextField account;
    @FXML private TextField bank;
    @FXML private VBox passwordForm;
    @FXML private PasswordField currentPassword;
    @FXML private PasswordField newPassword;
    @FXML private PasswordField confirmPassword;
    @FXML private Label passwordStatus;

    private final StudentService students = new StudentService();
    private final KorisnikService users = new KorisnikService();

    @FXML
    private void initialize() {
        SessionUser  actor = Session.getCurrentUser();
        if (actor == null) {
            throw new SecurityException("Sesija nije aktivna. Prijavite se ponovo.");
        }
        fullName.setText(actor.fullName());
        username.setText(actor.korisnickoIme());
        email.setText(actor.email());
        role.setText(actor.role().displayName());

        boolean isStudent = actor.role() == Role.STUDENT;
        studentSection.setVisible(isStudent);
        studentSection.setManaged(isStudent);
        if (isStudent) {
            setOptionalChoices(cycle, "Odaberite ciklus", List.of(CiklusStudija.values()), CiklusStudija::name);
            setOptionalChoices(year, "Odaberite godinu", IntStream.rangeClosed(1, 8).boxed().toList(), Object::toString);
            setOptionalChoices(accountType, "Bez računa", List.of(VrstaRacuna.values()),
                    value -> value == VrstaRacuna.DOMACI ? "Domaći račun" : "IBAN (BiH)");
            accountType.valueProperty().addListener((observable, before, after) -> updateAccountHint(after));
            updateAccountHint(accountType.getValue());
            onLoad();
        }
    }

    private <T> void setOptionalChoices(ChoiceBox<T> box, String emptyLabel, List<T> values,
                                        Function<T, String> display) {
        box.getItems().add(null);
        box.getItems().addAll(values);
        box.setConverter(new StringConverter<>() {
            @Override public String toString(T value) { return value == null ? emptyLabel : display.apply(value); }
            @Override public T fromString(String value) { return null; }
        });
    }

    private void updateAccountHint(VrstaRacuna type) {
        account.setPromptText(type == VrstaRacuna.IBAN ? "BA + 18 cifara" : "16 cifara za domaći račun");
    }

    @FXML
    private void onLoad() {
        AccountTask.run(studentSection, studentStatus, students::loadOwnProfile, student -> {
            fill(student);
            studentForm.setVisible(true);
            studentForm.setManaged(true);
        });
    }

    private void fill(Student student) {
        profileJmbg.setText(student.getJmbg());
        profileBirthDate.setText(DISPLAY_DATE.format(student.getDatumRodjenja()));
        parentName.setText(student.getImeRoditelja());
        address.setText(student.getAdresa());
        town.setText(student.getMjesto());
        municipality.setText(student.getOpcina());
        phone.setText(student.getTelefon());
        university.setText(student.getNazivUniverziteta());
        faculty.setText(student.getNazivFakulteta());
        program.setText(student.getSmjer());
        cycle.setValue(student.getCiklusStudija());
        year.setValue(student.getGodinaStudija());
        index.setText(student.getBrojIndeksa());
        average.setText(student.getProsjekOcjena() == null ? "" : student.getProsjekOcjena().toPlainString());
        accountType.setValue(student.getVrstaRacuna());
        account.setText(student.getBrojRacuna());
        bank.setText(student.getNazivBanke());
    }

    @FXML
    private void onSaveProfile() {
        Student input = new Student();
        input.setImeRoditelja(parentName.getText());
        input.setAdresa(address.getText());
        input.setMjesto(town.getText());
        input.setOpcina(municipality.getText());
        input.setTelefon(phone.getText());
        input.setNazivUniverziteta(university.getText());
        input.setNazivFakulteta(faculty.getText());
        input.setSmjer(program.getText());
        input.setCiklusStudija(cycle.getValue());
        input.setBrojIndeksa(index.getText());
        input.setVrstaRacuna(accountType.getValue());
        input.setBrojRacuna(account.getText());
        input.setNazivBanke(bank.getText());
        input.setGodinaStudija(year.getValue());
        String averageValue = average.getText().strip();
        if (!averageValue.isEmpty()) {
            if (!averageValue.matches("[0-9]{1,2}([.,][0-9]{1,2})?")) {
                AccountTask.message(studentStatus, "Unesite prosjek s najviše dvije decimale, npr. 8,50.", true);
                return;
            }
            input.setProsjekOcjena(new BigDecimal(averageValue.replace(',', '.')));
        }
        AccountTask.run(studentSection, studentStatus, () -> students.updateOwnProfile(input), student -> {
            fill(student);
            AccountTask.success(studentStatus, "Studentski profil je sačuvan.");
        });
    }


    @FXML
    private void onChangePassword() {
        String current = currentPassword.getText();
        String replacement = newPassword.getText();

        if (!replacement.equals(confirmPassword.getText())) {
            AccountTask.message(
                    passwordStatus,
                    "Lozinke se ne podudaraju.",
                    true
            );
            return;
        }

        SessionUser actor = Session.getCurrentUser();

        AccountTask.run(passwordForm, passwordStatus, () -> {
            users.changeOwnPassword(current, replacement);
            return null;
        }, ignored -> {
            currentPassword.clear();
            newPassword.clear();
            confirmPassword.clear();

            if (Session.clearIfCurrent(actor)) {
                try {
                    SceneNavigator.show("login.fxml", "Prijava");
                } catch (IOException exception) {
                    AccountTask.message(
                            passwordStatus,
                            "Lozinka je promijenjena. "
                                    + "Odjavljeni ste. "
                                    + "Ponovo otvorite aplikaciju za prijavu.",
                            true
                    );
                }
            }
        });
    }


}
