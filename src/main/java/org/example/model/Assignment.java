
package org.example.model;

import java.time.LocalDateTime;

public class Assignment {

    private Long id;
    private Long prijavaId;
    private Long komisijaKorisnikId;
    private Long dodijelioKorisnikId;

    private StatusDodjele status = StatusDodjele.DODIJELJENA;
    private LocalDateTime dodijeljenoAt;
    private LocalDateTime zavrsenoAt;

    private String napomena;
    public Assignment() {}

    public Assignment(Long prijavaId, Long komisijaKorisnikId, Long dodijelioKorisnikId) {
        this.prijavaId = prijavaId;
        this.komisijaKorisnikId = komisijaKorisnikId;
        this.dodijelioKorisnikId = dodijelioKorisnikId;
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

    public Long getKomisijaKorisnikId() {
        return komisijaKorisnikId;
    }

    public void setKomisijaKorisnikId(Long komisijaKorisnikId) {
        this.komisijaKorisnikId = komisijaKorisnikId;
    }

    public Long getDodijelioKorisnikId() {
        return dodijelioKorisnikId;
    }

    public void setDodijelioKorisnikId(Long dodijelioKorisnikId) {
        this.dodijelioKorisnikId = dodijelioKorisnikId;
    }

    public StatusDodjele getStatus() {
        return status;
    }

    public void setStatus(StatusDodjele status) {
        this.status = status;
    }

    public LocalDateTime getDodijeljenoAt() {
        return dodijeljenoAt;
    }

    public void setDodijeljenoAt(LocalDateTime dodijeljenoAt) {
        this.dodijeljenoAt = dodijeljenoAt;
    }

    public LocalDateTime getZavrsenoAt() {
        return zavrsenoAt;
    }

    public void setZavrsenoAt(LocalDateTime zavrsenoAt) {
        this.zavrsenoAt = zavrsenoAt;
    }

    public String getNapomena() {
        return napomena;
    }

    public void setNapomena(String napomena) {
        this.napomena = napomena;
    }
}
