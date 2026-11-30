
package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class Student {

    private Long id;
    private Long korisnikId;

    private String imeRoditelja;
    private String jmbg;
    private LocalDate datumRodjenja;

    private String adresa;
    private String mjesto;
    private String opcina;
    private String telefon;

    private String nazivFakulteta;
    private String nazivUniverziteta;
    private String smjer;
    private CiklusStudija ciklusStudija;
    private Integer godinaStudija;
    private String brojIndeksa;
    private BigDecimal prosjekOcjena;

    private String brojRacuna;
    private VrstaRacuna vrstaRacuna;
    private String nazivBanke;

    private LocalDateTime kreiranAt;
    private LocalDateTime azuriranAt;

    public Student() {}

    public Student(Long korisnikId, LocalDate datumRodjenja, String adresa, String mjesto, String opcina) {
        this.korisnikId = korisnikId;
        this.datumRodjenja = datumRodjenja;
        this.adresa = adresa;
        this.mjesto = mjesto;
        this.opcina = opcina;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getKorisnikId() {
        return korisnikId;
    }

    public void setKorisnikId(Long korisnikId) {
        this.korisnikId = korisnikId;
    }

    public String getImeRoditelja() {
        return imeRoditelja;
    }

    public void setImeRoditelja(String imeRoditelja) {
        this.imeRoditelja = imeRoditelja;
    }

    public String getJmbg() {
        return jmbg;
    }

    public void setJmbg(String jmbg) {
        this.jmbg = jmbg;
    }

    public LocalDate getDatumRodjenja() {
        return datumRodjenja;
    }

    public void setDatumRodjenja(LocalDate datumRodjenja) {
        this.datumRodjenja = datumRodjenja;
    }

    public String getAdresa() {
        return adresa;
    }

    public void setAdresa(String adresa) {
        this.adresa = adresa;
    }

    public String getMjesto() {
        return mjesto;
    }

    public void setMjesto(String mjesto) {
        this.mjesto = mjesto;
    }

    public String getOpcina() {
        return opcina;
    }

    public void setOpcina(String opcina) {
        this.opcina = opcina;
    }

    public String getTelefon() {
        return telefon;
    }

    public void setTelefon(String telefon) {
        this.telefon = telefon;
    }

    public String getNazivFakulteta() {
        return nazivFakulteta;
    }

    public void setNazivFakulteta(String nazivFakulteta) {
        this.nazivFakulteta = nazivFakulteta;
    }

    public String getNazivUniverziteta() {
        return nazivUniverziteta;
    }

    public void setNazivUniverziteta(String nazivUniverziteta) {
        this.nazivUniverziteta = nazivUniverziteta;
    }

    public String getSmjer() {
        return smjer;
    }

    public void setSmjer(String smjer) {
        this.smjer = smjer;
    }

    public CiklusStudija getCiklusStudija() {
        return ciklusStudija;
    }

    public void setCiklusStudija(CiklusStudija ciklusStudija) {
        this.ciklusStudija = ciklusStudija;
    }

    public Integer getGodinaStudija() {
        return godinaStudija;
    }

    public void setGodinaStudija(Integer godinaStudija) {
        this.godinaStudija = godinaStudija;
    }

    public String getBrojIndeksa() {
        return brojIndeksa;
    }

    public void setBrojIndeksa(String brojIndeksa) {
        this.brojIndeksa = brojIndeksa;
    }

    public BigDecimal getProsjekOcjena() {
        return prosjekOcjena;
    }

    public void setProsjekOcjena(BigDecimal prosjekOcjena) {
        this.prosjekOcjena = prosjekOcjena;
    }

    public String getBrojRacuna() {
        return brojRacuna;
    }

    public void setBrojRacuna(String brojRacuna) {
        this.brojRacuna = brojRacuna;
    }

    public VrstaRacuna getVrstaRacuna() {
        return vrstaRacuna;
    }

    public void setVrstaRacuna(VrstaRacuna vrstaRacuna) {
        this.vrstaRacuna = vrstaRacuna;
    }

    public String getNazivBanke() {
        return nazivBanke;
    }

    public void setNazivBanke(String nazivBanke) {
        this.nazivBanke = nazivBanke;
    }

    public LocalDateTime getKreiranAt() {
        return kreiranAt;
    }

    public void setKreiranAt(LocalDateTime kreiranAt) {
        this.kreiranAt = kreiranAt;
    }

    public LocalDateTime getAzuriranAt() {
        return azuriranAt;
    }

    public void setAzuriranAt(LocalDateTime azuriranAt) {
        this.azuriranAt = azuriranAt;
    }
}
