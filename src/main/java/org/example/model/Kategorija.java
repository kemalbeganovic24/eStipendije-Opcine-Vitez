
package org.example.model;

import java.math.BigDecimal;

public class Kategorija {

    private Long id;
    private Long konkursId;
    private String naziv;
    private String opis;
    private Long kvotaStipendija;
    private BigDecimal minProsjek;
    private boolean aktivna = true;
    public Kategorija() {}

    public Kategorija(Long konkursId, String naziv, String opis, Long kvotaStipendija, BigDecimal minProsjek, boolean aktivna) {
        this.konkursId = konkursId;
        this.naziv = naziv;
        this.opis = opis;
        this.kvotaStipendija = kvotaStipendija;
        this.minProsjek = minProsjek;
        this.aktivna = aktivna;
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

    public Long getKvotaStipendija() {
        return kvotaStipendija;
    }

    public void setKvotaStipendija(Long kvotaStipendija) {
        this.kvotaStipendija = kvotaStipendija;
    }

    public BigDecimal getMinProsjek() {
        return minProsjek;
    }

    public void setMinProsjek(BigDecimal minProsjek) {
        this.minProsjek = minProsjek;
    }

    public boolean isAktivna() {
        return aktivna;
    }

    public void setAktivna(boolean aktivna) {
        this.aktivna = aktivna;
    }
}
