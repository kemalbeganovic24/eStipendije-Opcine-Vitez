package org.example.dao;

import org.example.model.CiklusStudija;
import org.example.model.Student;
import org.example.model.VrstaRacuna;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

public class StudentDao {

    private static final String DETAILS = "ime_roditelja = ?, adresa = ?, mjesto = ?, opcina = ?, telefon = ?, "
            + "naziv_fakulteta = ?, naziv_univerziteta = ?, smjer = ?, ciklus_studija = ?, godina_studija = ?, "
            + "broj_indeksa = ?, prosjek_ocjena = ?, broj_racuna = ?, vrsta_racuna = ?, naziv_banke = ?";

    public void insert(Connection connection, long userId, Student student) throws SQLException {
        String sql = "INSERT INTO studenti SET " + DETAILS + ", korisnik_id = ?, jmbg = ?, datum_rodjenja = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindDetails(statement, student);
            statement.setLong(16, userId);
            statement.setString(17, student.getJmbg());
            statement.setObject(18, student.getDatumRodjenja());
            statement.executeUpdate();
        }
    }

    public Optional<Student> findByUserId(Connection connection, long userId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM studenti WHERE korisnik_id = ?")) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(map(result)) : Optional.empty();
            }
        }
    }

    public Optional<Student> findByJmbg(Connection connection, String jmbg) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM studenti WHERE jmbg = ?", StudentDao::map, jmbg);
    }

    public void update(Connection connection, long userId, Student student) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE studenti SET " + DETAILS + " WHERE korisnik_id = ?")) {
            bindDetails(statement, student);
            statement.setLong(16, userId);
            statement.executeUpdate();
        }
    }

    public void updateContact(Connection connection, long userId, String parent, String address, String town,
                              String municipality, String phone) throws SQLException {
        JdbcQueries.modify(connection, """
                UPDATE studenti SET ime_roditelja = ?, adresa = ?, mjesto = ?, opcina = ?, telefon = ?
                WHERE korisnik_id = ?
                """, parent, address, town, municipality, phone, userId);
    }

    private void bindDetails(PreparedStatement statement, Student student) throws SQLException {
        statement.setString(1, student.getImeRoditelja());
        statement.setString(2, student.getAdresa());
        statement.setString(3, student.getMjesto());
        statement.setString(4, student.getOpcina());
        statement.setString(5, student.getTelefon());
        statement.setString(6, student.getNazivFakulteta());
        statement.setString(7, student.getNazivUniverziteta());
        statement.setString(8, student.getSmjer());
        statement.setString(9, student.getCiklusStudija() == null ? null : student.getCiklusStudija().name());
        statement.setObject(10, student.getGodinaStudija());
        statement.setString(11, student.getBrojIndeksa());
        statement.setBigDecimal(12, student.getProsjekOcjena());
        statement.setString(13, student.getBrojRacuna());
        statement.setString(14, student.getVrstaRacuna() == null ? null : student.getVrstaRacuna().name());
        statement.setString(15, student.getNazivBanke());
    }

    static Student map(ResultSet result) throws SQLException {
        Student student = new Student();
        student.setId(result.getLong("id"));
        student.setKorisnikId(result.getLong("korisnik_id"));
        student.setImeRoditelja(result.getString("ime_roditelja"));
        student.setJmbg(result.getString("jmbg"));
        student.setDatumRodjenja(result.getObject("datum_rodjenja", LocalDate.class));
        student.setAdresa(result.getString("adresa"));
        student.setMjesto(result.getString("mjesto"));
        student.setOpcina(result.getString("opcina"));
        student.setTelefon(result.getString("telefon"));
        student.setNazivFakulteta(result.getString("naziv_fakulteta"));
        student.setNazivUniverziteta(result.getString("naziv_univerziteta"));
        student.setSmjer(result.getString("smjer"));
        String cycle = result.getString("ciklus_studija");
        student.setCiklusStudija(cycle == null ? null : CiklusStudija.valueOf(cycle));
        student.setGodinaStudija(result.getObject("godina_studija", Integer.class));
        student.setBrojIndeksa(result.getString("broj_indeksa"));
        student.setProsjekOcjena(result.getBigDecimal("prosjek_ocjena"));
        student.setBrojRacuna(result.getString("broj_racuna"));
        String accountType = result.getString("vrsta_racuna");
        student.setVrstaRacuna(accountType == null ? null : VrstaRacuna.valueOf(accountType));
        student.setNazivBanke(result.getString("naziv_banke"));
        student.setKreiranAt(result.getObject("kreiran_at", LocalDateTime.class));
        student.setAzuriranAt(result.getObject("azuriran_at", LocalDateTime.class));
        return student;
    }
}
