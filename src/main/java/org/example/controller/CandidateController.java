package org.example.controller;

import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.example.model.CiklusStudija;
import org.example.model.Role;
import org.example.model.Student;
import org.example.model.VrstaRacuna;
import org.example.service.Authorization;
import org.example.service.StudentService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

public class CandidateController {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu[.]")
            .withResolverStyle(ResolverStyle.STRICT);

    @FXML private VBox screen;
    @FXML private VBox studentForm;
    @FXML private Label fullName;
    @FXML private Node identity;
    @FXML private Node newIdentity;
    @FXML private TextField jmbg;
    @FXML private TextField birthDate;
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
    @FXML private Label studentStatus;
    @FXML private Button saveButton;

    private final StudentService students = new StudentService();
    private Student savedProfile;

    @FXML
    private void initialize() {
        fullName.setText(Authorization.require(Role.STUDENT).fullName());
        setOptionalChoices(cycle, "Odaberite ciklus", List.of(CiklusStudija.values()), CiklusStudija::name);
        setOptionalChoices(year, "Odaberite godinu", IntStream.rangeClosed(1, 8).boxed().toList(), Object::toString);
        setOptionalChoices(accountType, "Bez računa", List.of(VrstaRacuna.values()),
                value -> value == VrstaRacuna.DOMACI ? "Domaći račun" : "IBAN (BiH)");
        accountType.valueProperty().addListener((observable, before, after) -> updateAccountHint(after));
        updateAccountHint(accountType.getValue());

        ChangeListener<Object> clearSuccess = (observable, before, after) -> {
            if (studentStatus.getStyleClass().contains("success")) {
                AccountTask.message(studentStatus, "", false);
            }
        };
        for (TextField field : List.of(parentName, address, town, municipality, phone, university, faculty,
                program, index, average, account, bank)) {
            field.textProperty().addListener(clearSuccess);
        }
        for (ChoiceBox<?> choice : List.of(cycle, year, accountType)) {
            choice.valueProperty().addListener(clearSuccess);
        }
        onLoad();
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
        account.setPromptText(switch (type) {
            case DOMACI -> "16 cifara";
            case IBAN -> "BA + 18 cifara";
            case null -> "Odaberite vrstu računa";
        });
    }

    @FXML
    private void onLoad() {
        AccountTask.run(screen, studentStatus, students::findOwnProfile, profile -> {
            savedProfile = profile.orElse(null);
            onReset();
            show(studentForm, true);
        });
    }

    private void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    @FXML
    private void onReset() {
        boolean creating = savedProfile == null;
        show(newIdentity, creating);
        show(identity, !creating);
        saveButton.setText(creating ? "Kreiraj profil" : "Sačuvaj profil");
        AccountTask.message(studentStatus, "", false);
        jmbg.clear();
        birthDate.clear();
        Student student = creating ? new Student() : savedProfile;
        profileJmbg.setText(student.getJmbg());
        profileBirthDate.setText(creating ? "" : DATE.format(student.getDatumRodjenja()));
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
        boolean creating = savedProfile == null;
        Student input = new Student();
        if (creating) {
            input.setJmbg(jmbg.getText());
            try {
                input.setDatumRodjenja(LocalDate.parse(birthDate.getText().strip(), DATE));
            } catch (DateTimeParseException exception) {
                AccountTask.message(studentStatus, "Unesite važeći datum rođenja, npr. 04.05.2002.", true);
                birthDate.requestFocus();
                return;
            }
        }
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
                average.requestFocus();
                return;
            }
            input.setProsjekOcjena(new BigDecimal(averageValue.replace(',', '.')));
        }

        AccountTask.run(screen, studentStatus,
                () -> creating ? students.createOwnProfile(input) : students.updateOwnProfile(input),
                student -> {
                    savedProfile = student;
                    onReset();
                    AccountTask.success(studentStatus, creating
                            ? "Studentski profil je kreiran." : "Studentski profil je sačuvan.");
                });
    }
}
