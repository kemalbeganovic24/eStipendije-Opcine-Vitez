
package org.example.model;

import java.time.LocalDateTime;

public class AuditLog {

    private Long id;
    private Long korisnikId;
    private String ulogaSnapshot;

    private AkcijaAuditLog akcija;
    private String entitet;
    private Long entitetId;

    private String staraVrijednost;
    private String novaVrijednost;

    private String opis;
    private String ipAdresa;
    private LocalDateTime vrijemeAkcije;
    public AuditLog() {}

    public AuditLog(Long korisnikId, String ulogaSnapshot, AkcijaAuditLog akcija, String entitet, Long entitetId) {
        this.korisnikId = korisnikId;
        this.ulogaSnapshot = ulogaSnapshot;
        this.akcija = akcija;
        this.entitet = entitet;
        this.entitetId = entitetId;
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

    public String getUlogaSnapshot() {
        return ulogaSnapshot;
    }

    public void setUlogaSnapshot(String ulogaSnapshot) {
        this.ulogaSnapshot = ulogaSnapshot;
    }

    public AkcijaAuditLog getAkcija() {
        return akcija;
    }

    public void setAkcija(AkcijaAuditLog akcija) {
        this.akcija = akcija;
    }

    public String getEntitet() {
        return entitet;
    }

    public void setEntitet(String entitet) {
        this.entitet = entitet;
    }

    public Long getEntitetId() {
        return entitetId;
    }

    public void setEntitetId(Long entitetId) {
        this.entitetId = entitetId;
    }

    public String getStaraVrijednost() {
        return staraVrijednost;
    }

    public void setStaraVrijednost(String staraVrijednost) {
        this.staraVrijednost = staraVrijednost;
    }

    public String getNovaVrijednost() {
        return novaVrijednost;
    }

    public void setNovaVrijednost(String novaVrijednost) {
        this.novaVrijednost = novaVrijednost;
    }

    public String getOpis() {
        return opis;
    }

    public void setOpis(String opis) {
        this.opis = opis;
    }

    public String getIpAdresa() {
        return ipAdresa;
    }

    public void setIpAdresa(String ipAdresa) {
        this.ipAdresa = ipAdresa;
    }

    public LocalDateTime getVrijemeAkcije() {
        return vrijemeAkcije;
    }

    public void setVrijemeAkcije(LocalDateTime vrijemeAkcije) {
        this.vrijemeAkcije = vrijemeAkcije;
    }
}
