
package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class ScoreItem {

    private Long id;
    private Long prijavaId;
    private Long kriterijId;

    private BigDecimal ulaznaVrijednost;
    private BigDecimal automatskiBodovi = BigDecimal.ZERO;
    private BigDecimal korigovaniBodovi;
    private BigDecimal konacniBodovi = BigDecimal.ZERO;

    private boolean jeRucnoKorigovano = false;
    private String obrazlozenjeKorekcije;
    private Long korigovaoKorisnikId;
    private LocalDateTime korigovanoAt;

    private LocalDateTime kreiranAt;
    private LocalDateTime azuriranAt;
    public ScoreItem() {}

    public ScoreItem(Long prijavaId, Long kriterijId, BigDecimal ulaznaVrijednost, BigDecimal automatskiBodovi) {
        this.prijavaId = prijavaId;
        this.kriterijId = kriterijId;
        this.ulaznaVrijednost = ulaznaVrijednost;
        this.automatskiBodovi = automatskiBodovi;
        this.konacniBodovi = automatskiBodovi;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPrijavaId() {
        return prijavaId;
    }

    public void setPrijavaId(Long prijavaId) {
        this.prijavaId = prijavaId;
    }

    public Long getKriterijId() {
        return kriterijId;
    }

    public void setKriterijId(Long kriterijId) {
        this.kriterijId = kriterijId;
    }

    public BigDecimal getUlaznaVrijednost() {
        return ulaznaVrijednost;
    }

    public void setUlaznaVrijednost(BigDecimal ulaznaVrijednost) {
        this.ulaznaVrijednost = ulaznaVrijednost;
    }

    public BigDecimal getAutomatskiBodovi() {
        return automatskiBodovi;
    }

    public void setAutomatskiBodovi(BigDecimal automatskiBodovi) {
        this.automatskiBodovi = automatskiBodovi;
    }

    public BigDecimal getKorigovaniBodovi() {
        return korigovaniBodovi;
    }

    public void setKorigovaniBodovi(BigDecimal korigovaniBodovi) {
        this.korigovaniBodovi = korigovaniBodovi;
    }

    public BigDecimal getKonacniBodovi() {
        return konacniBodovi;
    }

    public void setKonacniBodovi(BigDecimal konacniBodovi) {
        this.konacniBodovi = konacniBodovi;
    }

    public boolean isJeRucnoKorigovano() {
        return jeRucnoKorigovano;
    }

    public void setJeRucnoKorigovano(boolean jeRucnoKorigovano) {
        this.jeRucnoKorigovano = jeRucnoKorigovano;
    }

    public String getObrazlozenjeKorekcije() {
        return obrazlozenjeKorekcije;
    }

    public void setObrazlozenjeKorekcije(String obrazlozenjeKorekcije) {
        this.obrazlozenjeKorekcije = obrazlozenjeKorekcije;
    }

    public Long getKorigovaoKorisnikId() {
        return korigovaoKorisnikId;
    }

    public void setKorigovaoKorisnikId(Long korigovaoKorisnikId) {
        this.korigovaoKorisnikId = korigovaoKorisnikId;
    }

    public LocalDateTime getKorigovanoAt() {
        return korigovanoAt;
    }

    public void setKorigovanoAt(LocalDateTime korigovanoAt) {
        this.korigovanoAt = korigovanoAt;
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
