
package org.example.model;

import java.time.LocalDateTime;

public class ApplicationDocument {

    private Long id;
    private Long prijavaId;
    private Long zahtjevDokumentaId;
    private Long clanDomacinstvaId;

    private Integer redniBroj = 1;
    private Integer verzija = 1;

    private Long pdfDatotekaId;

    private StatusDokumenta status = StatusDokumenta.NA_CEKANJU;
    private String napomenaKomisije;
    private Long pregledaoKorisnikId;
    private LocalDateTime pregledanoAt;

    private LocalDateTime kreiranAt;
    public ApplicationDocument() {}

    public ApplicationDocument(Long prijavaId, Long zahtjevDokumentaId, Long clanDomacinstvaId, Long pdfDatotekaId) {
        this.prijavaId = prijavaId;
        this.zahtjevDokumentaId = zahtjevDokumentaId;
        this.clanDomacinstvaId = clanDomacinstvaId;
        this.pdfDatotekaId = pdfDatotekaId;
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

    public Long getZahtjevDokumentaId() {
        return zahtjevDokumentaId;
    }

    public void setZahtjevDokumentaId(Long zahtjevDokumentaId) {
        this.zahtjevDokumentaId = zahtjevDokumentaId;
    }

    public Long getClanDomacinstvaId() {
        return clanDomacinstvaId;
    }

    public void setClanDomacinstvaId(Long clanDomacinstvaId) {
        this.clanDomacinstvaId = clanDomacinstvaId;
    }

    public Integer getRedniBroj() {
        return redniBroj;
    }

    public void setRedniBroj(Integer redniBroj) {
        this.redniBroj = redniBroj;
    }

    public Integer getVerzija() {
        return verzija;
    }

    public void setVerzija(Integer verzija) {
        this.verzija = verzija;
    }

    public Long getPdfDatotekaId() {
        return pdfDatotekaId;
    }

    public void setPdfDatotekaId(Long pdfDatotekaId) {
        this.pdfDatotekaId = pdfDatotekaId;
    }

    public StatusDokumenta getStatus() {
        return status;
    }

    public void setStatus(StatusDokumenta status) {
        this.status = status;
    }

    public String getNapomenaKomisije() {
        return napomenaKomisije;
    }

    public void setNapomenaKomisije(String napomenaKomisije) {
        this.napomenaKomisije = napomenaKomisije;
    }

    public Long getPregledaoKorisnikId() {
        return pregledaoKorisnikId;
    }

    public void setPregledaoKorisnikId(Long pregledaoKorisnikId) {
        this.pregledaoKorisnikId = pregledaoKorisnikId;
    }

    public LocalDateTime getPregledanoAt() {
        return pregledanoAt;
    }

    public void setPregledanoAt(LocalDateTime pregledanoAt) {
        this.pregledanoAt = pregledanoAt;
    }

    public LocalDateTime getKreiranAt() {
        return kreiranAt;
    }

    public void setKreiranAt(LocalDateTime kreiranAt) {
        this.kreiranAt = kreiranAt;
    }
}
