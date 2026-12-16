package org.example.model;

/**
 * Red iz šifrarnika izvori_bodovanja.
 * tipVrijednosti je BROJ, BOOL ili TEKST; nacinDobavljanja je SISTEM ili UNOS.
 */
public record IzvorBodovanja(String sifra, String naziv, String tipVrijednosti, String nacinDobavljanja) {
}
