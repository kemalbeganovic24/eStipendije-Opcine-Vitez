
package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Konkurs {

    private Long id;
    private String naziv;
    private String akademskaGodina;
    private String opis;
    private BigDecimal ukupanBudzet;
    private long brojStipendija;
    private LocalDateTime datumOd;
    private LocalDateTime datumDo;
    private LocalDateTime rokDopune;
    private LocalDateTime rokZalbi;
    private StatusKonkursa status = StatusKonkursa.NACRT;    private Long kreiraoKorisnikId;
    private Long izmijenioKorisnikId;
    private LocalDateTime kreiranAt;
    private LocalDateTime azuriranAt;

    public Konkurs() {}

    public Konkurs(String naziv, String akademskaGodina, String opis, BigDecimal ukupanBudzet, long brojStipendija, LocalDateTime datumOd, LocalDateTime datumDo, LocalDateTime rokDopune, LocalDateTime rokZalbi, StatusKonkursa status, Long kreiraoKorisnikId) {
        this.naziv = naziv;
        this.akademskaGodina = akademskaGodina;
        this.opis = opis;
        this.ukupanBudzet = ukupanBudzet;
        this.brojStipendija = brojStipendija;
        this.datumOd = datumOd;
        this.datumDo = datumDo;
        this.rokDopune = rokDopune;
        this.rokZalbi = rokZalbi;
        this.status = status;
        this.kreiraoKorisnikId = kreiraoKorisnikId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNaziv() {
        return naziv;
    }

    public void setNaziv(String naziv) {
        this.naziv = naziv;
    }

    public String getAkademskaGodina() {
        return akademskaGodina;
    }

    public void setAkademskaGodina(String akademskaGodina) {
        this.akademskaGodina = akademskaGodina;
    }

    public String getOpis() {
        return opis;
    }

    public void setOpis(String opis) {
        this.opis = opis;
    }

    public BigDecimal getUkupanBudzet() {
        return ukupanBudzet;
    }

    public void setUkupanBudzet(BigDecimal ukupanBudzet) {
        this.ukupanBudzet = ukupanBudzet;
    }

    public long getBrojStipendija() {
        return brojStipendija;
    }

    public void setBrojStipendija(long brojStipendija) {
        this.brojStipendija = brojStipendija;
    }

    public LocalDateTime getDatumOd() {
        return datumOd;
    }

    public void setDatumOd(LocalDateTime datumOd) {
        this.datumOd = datumOd;
    }

    public LocalDateTime getDatumDo() {
        return datumDo;
    }

    public void setDatumDo(LocalDateTime datumDo) {
        this.datumDo = datumDo;
    }

    public LocalDateTime getRokDopune() {
        return rokDopune;
    }

    public void setRokDopune(LocalDateTime rokDopune) {
        this.rokDopune = rokDopune;
    }

    public LocalDateTime getRokZalbi() {
        return rokZalbi;
    }

    public void setRokZalbi(LocalDateTime rokZalbi) {
        this.rokZalbi = rokZalbi;
    }

    public StatusKonkursa getStatus() {
        return status;
    }

    public void setStatus(StatusKonkursa status) {
        this.status = status;
    }

    public Long getKreiraoKorisnikId() {
        return kreiraoKorisnikId;
    }

    public void setKreiraoKorisnikId(Long kreiraoKorisnikId) {
        this.kreiraoKorisnikId = kreiraoKorisnikId;
    }

    public Long getIzmijenioKorisnikId() {
        return izmijenioKorisnikId;
    }

    public void setIzmijenioKorisnikId(Long izmijenioKorisnikId) {
        this.izmijenioKorisnikId = izmijenioKorisnikId;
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
