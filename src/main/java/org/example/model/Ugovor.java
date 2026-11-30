
package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class Ugovor {

    private Long id;

    private Long prijavaId;
    private Long rangStavkaId;
    private Long sablonId;

    private String brojUgovora;
    private String brojRacunaSnapshot;
    private String nazivBankeSnapshot;

    private LocalDate datumUgovora;
    private LocalDate datumPotpisivanja;

    private BigDecimal mjesecniIznos;
    private Integer brojRata;
    private BigDecimal ukupniIznos;

    private StatusUgovora status = StatusUgovora.NACRT;
    private Long pdfDatotekaId;
    private Long kreiraoKorisnikId;
    private LocalDateTime kreiranAt;
    public Ugovor() {}

    public Ugovor(Long prijavaId, Long rangStavkaId, Long sablonId, String brojUgovora, String brojRacunaSnapshot, String nazivBankeSnapshot, LocalDate datumUgovora, BigDecimal mjesecniIznos, Integer brojRata, Long kreiraoKorisnikId) {
        this.prijavaId = prijavaId;
        this.rangStavkaId = rangStavkaId;
        this.sablonId = sablonId;
        this.brojUgovora = brojUgovora;
        this.brojRacunaSnapshot = brojRacunaSnapshot;
        this.nazivBankeSnapshot = nazivBankeSnapshot;
        this.datumUgovora = datumUgovora;
        this.mjesecniIznos = mjesecniIznos;
        this.brojRata = brojRata;
        this.kreiraoKorisnikId = kreiraoKorisnikId;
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

    public Long getRangStavkaId() {
        return rangStavkaId;
    }

    public void setRangStavkaId(Long rangStavkaId) {
        this.rangStavkaId = rangStavkaId;
    }

    public Long getSablonId() {
        return sablonId;
    }

    public void setSablonId(Long sablonId) {
        this.sablonId = sablonId;
    }

    public String getBrojUgovora() {
        return brojUgovora;
    }

    public void setBrojUgovora(String brojUgovora) {
        this.brojUgovora = brojUgovora;
    }

    public String getBrojRacunaSnapshot() {
        return brojRacunaSnapshot;
    }

    public void setBrojRacunaSnapshot(String brojRacunaSnapshot) {
        this.brojRacunaSnapshot = brojRacunaSnapshot;
    }

    public String getNazivBankeSnapshot() {
        return nazivBankeSnapshot;
    }

    public void setNazivBankeSnapshot(String nazivBankeSnapshot) {
        this.nazivBankeSnapshot = nazivBankeSnapshot;
    }

    public LocalDate getDatumUgovora() {
        return datumUgovora;
    }

    public void setDatumUgovora(LocalDate datumUgovora) {
        this.datumUgovora = datumUgovora;
    }

    public LocalDate getDatumPotpisivanja() {
        return datumPotpisivanja;
    }

    public void setDatumPotpisivanja(LocalDate datumPotpisivanja) {
        this.datumPotpisivanja = datumPotpisivanja;
    }

    public BigDecimal getMjesecniIznos() {
        return mjesecniIznos;
    }

    public void setMjesecniIznos(BigDecimal mjesecniIznos) {
        this.mjesecniIznos = mjesecniIznos;
    }

    public Integer getBrojRata() {
        return brojRata;
    }

    public void setBrojRata(Integer brojRata) {
        this.brojRata = brojRata;
    }

    public BigDecimal getUkupniIznos() {
        return ukupniIznos;
    }

    public void setUkupniIznos(BigDecimal ukupniIznos) {
        this.ukupniIznos = ukupniIznos;
    }

    public StatusUgovora getStatus() {
        return status;
    }

    public void setStatus(StatusUgovora status) {
        this.status = status;
    }

    public Long getPdfDatotekaId() {
        return pdfDatotekaId;
    }

    public void setPdfDatotekaId(Long pdfDatotekaId) {
        this.pdfDatotekaId = pdfDatotekaId;
    }

    public Long getKreiraoKorisnikId() {
        return kreiraoKorisnikId;
    }

    public void setKreiraoKorisnikId(Long kreiraoKorisnikId) {
        this.kreiraoKorisnikId = kreiraoKorisnikId;
    }

    public LocalDateTime getKreiranAt() {
        return kreiranAt;
    }

    public void setKreiranAt(LocalDateTime kreiranAt) {
        this.kreiranAt = kreiranAt;
    }
}
