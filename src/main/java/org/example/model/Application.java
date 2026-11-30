
package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Application {

    private Long id;
    private Long studentId;
    private Long konkursId;
    private Long kategorijaId;

    private String fakultetSnapshot;
    private String univerzitetSnapshot;
    private String smjerSnapshot;
    private CiklusStudija ciklusStudijaSnapshot;
    private Integer godinaStudijaSnapshot;
    private BigDecimal prosjekOcjenaSnapshot;

    private String brojProtokola;
    private LocalDateTime vrijemeZaprimanja;

    private StatusPrijave status = StatusPrijave.DRAFT;
    private String napomena;

    private LocalDateTime kreiranAt;
    private LocalDateTime azuriranAt;

    public Application() {}

    public Application(Long studentId, Long konkursId, Long kategorijaId) {
        this.studentId = studentId;
        this.konkursId = konkursId;
        this.kategorijaId = kategorijaId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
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

    public String getFakultetSnapshot() {
        return fakultetSnapshot;
    }

    public void setFakultetSnapshot(String fakultetSnapshot) {
        this.fakultetSnapshot = fakultetSnapshot;
    }

    public String getUniverzitetSnapshot() {
        return univerzitetSnapshot;
    }

    public void setUniverzitetSnapshot(String univerzitetSnapshot) {
        this.univerzitetSnapshot = univerzitetSnapshot;
    }

    public String getSmjerSnapshot() {
        return smjerSnapshot;
    }

    public void setSmjerSnapshot(String smjerSnapshot) {
        this.smjerSnapshot = smjerSnapshot;
    }

    public CiklusStudija getCiklusStudijaSnapshot() {
        return ciklusStudijaSnapshot;
    }

    public void setCiklusStudijaSnapshot(CiklusStudija ciklusStudijaSnapshot) {
        this.ciklusStudijaSnapshot = ciklusStudijaSnapshot;
    }

    public Integer getGodinaStudijaSnapshot() {
        return godinaStudijaSnapshot;
    }

    public void setGodinaStudijaSnapshot(Integer godinaStudijaSnapshot) {
        this.godinaStudijaSnapshot = godinaStudijaSnapshot;
    }

    public BigDecimal getProsjekOcjenaSnapshot() {
        return prosjekOcjenaSnapshot;
    }

    public void setProsjekOcjenaSnapshot(BigDecimal prosjekOcjenaSnapshot) {
        this.prosjekOcjenaSnapshot = prosjekOcjenaSnapshot;
    }

    public String getBrojProtokola() {
        return brojProtokola;
    }

    public void setBrojProtokola(String brojProtokola) {
        this.brojProtokola = brojProtokola;
    }

    public LocalDateTime getVrijemeZaprimanja() {
        return vrijemeZaprimanja;
    }

    public void setVrijemeZaprimanja(LocalDateTime vrijemeZaprimanja) {
        this.vrijemeZaprimanja = vrijemeZaprimanja;
    }

    public StatusPrijave getStatus() {
        return status;
    }

    public void setStatus(StatusPrijave status) {
        this.status = status;
    }

    public String getNapomena() {
        return napomena;
    }

    public void setNapomena(String napomena) {
        this.napomena = napomena;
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
