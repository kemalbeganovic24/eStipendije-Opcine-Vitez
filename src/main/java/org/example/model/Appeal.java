
package org.example.model;

import java.time.LocalDateTime;

public class Appeal {

    private Long id;
    private Long prijavaId;
    private Long rangListaId;

    private String tekstZalbe;
    private Long prilogPdfId;

    private LocalDateTime podnesenaAt;

    private StatusZalbe status = StatusZalbe.PODNESENA;
    private String odlukaObrazlozenje;
    private Long rijesioKorisnikId;
    private LocalDateTime rijesenoAt;
    public Appeal() {}

    public Appeal(Long prijavaId, Long rangListaId, String tekstZalbe) {
        this.prijavaId = prijavaId;
        this.rangListaId = rangListaId;
        this.tekstZalbe = tekstZalbe;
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

    public Long getRangListaId() {
        return rangListaId;
    }

    public void setRangListaId(Long rangListaId) {
        this.rangListaId = rangListaId;
    }

    public String getTekstZalbe() {
        return tekstZalbe;
    }

    public void setTekstZalbe(String tekstZalbe) {
        this.tekstZalbe = tekstZalbe;
    }

    public Long getPrilogPdfId() {
        return prilogPdfId;
    }

    public void setPrilogPdfId(Long prilogPdfId) {
        this.prilogPdfId = prilogPdfId;
    }

    public LocalDateTime getPodnesenaAt() {
        return podnesenaAt;
    }

    public void setPodnesenaAt(LocalDateTime podnesenaAt) {
        this.podnesenaAt = podnesenaAt;
    }

    public StatusZalbe getStatus() {
        return status;
    }

    public void setStatus(StatusZalbe status) {
        this.status = status;
    }

    public String getOdlukaObrazlozenje() {
        return odlukaObrazlozenje;
    }

    public void setOdlukaObrazlozenje(String odlukaObrazlozenje) {
        this.odlukaObrazlozenje = odlukaObrazlozenje;
    }

    public Long getRijesioKorisnikId() {
        return rijesioKorisnikId;
    }

    public void setRijesioKorisnikId(Long rijesioKorisnikId) {
        this.rijesioKorisnikId = rijesioKorisnikId;
    }

    public LocalDateTime getRijesenoAt() {
        return rijesenoAt;
    }

    public void setRijesenoAt(LocalDateTime rijesenoAt) {
        this.rijesenoAt = rijesenoAt;
    }
}
