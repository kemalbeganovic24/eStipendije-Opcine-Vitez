
package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Kriterij {

    private Long id;
    private Long konkursId;
    private Long kategorijaId;
    private String naziv;
    private String opis;
    private TipKriterija tipKriterija;
    private String izvorSifra;
    private BigDecimal koeficijent;
    private BigDecimal fiksniBodovi;
    private BigDecimal maxBodova;
    private boolean aktivan = true;
    private LocalDateTime kreiranAt;
    private LocalDateTime azuriranAt;

    public Kriterij() {}

    public Kriterij(Long konkursId, Long kategorijaId, String naziv, String opis, TipKriterija tipKriterija, String izvorSifra, BigDecimal koeficijent, BigDecimal fiksniBodovi, BigDecimal maxBodova, boolean aktivan) {
        this.konkursId = konkursId;
        this.kategorijaId = kategorijaId;
        this.naziv = naziv;
        this.opis = opis;
        this.tipKriterija = tipKriterija;
        this.izvorSifra = izvorSifra;
        this.koeficijent = koeficijent;
        this.fiksniBodovi = fiksniBodovi;
        this.maxBodova = maxBodova;
        this.aktivan = aktivan;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getKonkursId() {
        return konkursId;
    }

    public void setKonkursId(Long konkursId) {
        this.konkursId = konkursId;
    }

    public Long getKategorijaId() {
        return kategorijaId;
    }

    public void setKategorijaId(Long kategorijaId) {
        this.kategorijaId = kategorijaId;
    }

    public String getNaziv() {
        return naziv;
    }

    public void setNaziv(String naziv) {
        this.naziv = naziv;
    }

    public String getOpis() {
        return opis;
    }

    public void setOpis(String opis) {
        this.opis = opis;
    }

    public TipKriterija getTipKriterija() {
        return tipKriterija;
    }

    public void setTipKriterija(TipKriterija tipKriterija) {
        this.tipKriterija = tipKriterija;
    }

    public String getIzvorSifra() {
        return izvorSifra;
    }

    public void setIzvorSifra(String izvorSifra) {
        this.izvorSifra = izvorSifra;
    }

    public BigDecimal getKoeficijent() {
        return koeficijent;
    }

    public void setKoeficijent(BigDecimal koeficijent) {
        this.koeficijent = koeficijent;
    }

    public BigDecimal getFiksniBodovi() {
        return fiksniBodovi;
    }

    public void setFiksniBodovi(BigDecimal fiksniBodovi) {
        this.fiksniBodovi = fiksniBodovi;
    }

    public BigDecimal getMaxBodova() {
        return maxBodova;
    }

    public void setMaxBodova(BigDecimal maxBodova) {
        this.maxBodova = maxBodova;
    }

    public boolean isAktivan() {
        return aktivan;
    }

    public void setAktivan(boolean aktivan) {
        this.aktivan = aktivan;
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
