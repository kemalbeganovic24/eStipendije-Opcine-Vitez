
package org.example.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class StudentTest {

    @Test
    void noviStudentNemaDodijeljenId() {
        Student student = new Student();

        assertNull(student.getId());
        assertNull(student.getKorisnikId());
    }

    @Test
    void konstruktorIspravnoPostavljaObaveznePodatke() {
        LocalDate datumRodjenja = LocalDate.of(2003, 6, 15);

        Student student = new Student(
                5L,
                datumRodjenja,
                "Ulica 12",
                "Vitez",
                "Vitez"
        );

        assertEquals(5L, student.getKorisnikId());
        assertEquals(datumRodjenja, student.getDatumRodjenja());
        assertEquals("Ulica 12", student.getAdresa());
        assertEquals("Vitez", student.getMjesto());
        assertEquals("Vitez", student.getOpcina());
    }

    @Test
    void setteriIspravnoPostavljajuPodatkeOStudiranju() {
        Student student = new Student();

        student.setNazivFakulteta("Politehnicki fakultet");
        student.setCiklusStudija(CiklusStudija.I);
        student.setGodinaStudija(3);
        student.setProsjekOcjena(new BigDecimal("8.75"));

        assertEquals("Politehnicki fakultet",
                student.getNazivFakulteta());
        assertEquals(CiklusStudija.I, student.getCiklusStudija());
        assertEquals(3, student.getGodinaStudija());
        assertEquals(0, new BigDecimal("8.75")
                .compareTo(student.getProsjekOcjena()));
    }

    @Test
    void vrstaRacunaSeIspravnoPostavlja() {
        Student student = new Student();

        student.setVrstaRacuna(VrstaRacuna.IBAN);
        assertEquals(VrstaRacuna.IBAN, student.getVrstaRacuna());

        student.setVrstaRacuna(VrstaRacuna.DOMACI);
        assertEquals(VrstaRacuna.DOMACI, student.getVrstaRacuna());
    }

}
