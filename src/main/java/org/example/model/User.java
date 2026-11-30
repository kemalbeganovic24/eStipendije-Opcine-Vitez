
package org.example.model;

import java.time.LocalDateTime;

public class User {

    private Long id;
    private Integer ulogaId;
    private String ime;
    private String prezime;
    private String korisnickoIme;
    private String email;
    private String lozinkaHash;
    private boolean aktivan = true;
    private int neuspjeliPokusaji = 0;
    private LocalDateTime zakljucanDo;
    private LocalDateTime zadnjaPrijavaAt;
    private LocalDateTime kreiranAt;
    private LocalDateTime azuriranAt;

    public User() {
    }

    public User(Integer ulogaId, String ime, String prezime, String korisnickoIme, String email, String lozinkaHash, boolean aktivan) {
        this.ulogaId = ulogaId;
        this.ime = ime;
        this.prezime = prezime;
        this.korisnickoIme = korisnickoIme;
        this.email = email;
        this.lozinkaHash = lozinkaHash;
        this.aktivan = aktivan;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getUlogaId() {
        return ulogaId;
    }

    public void setUlogaId(Integer ulogaId) {
        this.ulogaId = ulogaId;
    }

    public String getIme() {
        return ime;
    }

    public void setIme(String ime) {
        this.ime = ime;
    }

    public String getPrezime() {
        return prezime;
    }

    public void setPrezime(String prezime) {
        this.prezime = prezime;
    }

    public String getKorisnickoIme() {
        return korisnickoIme;
    }

    public void setKorisnickoIme(String korisnickoIme) {
        this.korisnickoIme = korisnickoIme;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public boolean isAktivan() {
        return aktivan;
    }

    public void setAktivan(boolean aktivan) {
        this.aktivan = aktivan;
    }

    public int getNeuspjeliPokusaji() {
        return neuspjeliPokusaji;
    }

    public void setNeuspjeliPokusaji(int neuspjeliPokusaji) {
        this.neuspjeliPokusaji = neuspjeliPokusaji;
    }

    public LocalDateTime getZakljucanDo() {
        return zakljucanDo;
    }

    public void setZakljucanDo(LocalDateTime zakljucanDo) {
        this.zakljucanDo = zakljucanDo;
    }

    public LocalDateTime getZadnjaPrijavaAt() {
        return zadnjaPrijavaAt;
    }

    public void setZadnjaPrijavaAt(LocalDateTime zadnjaPrijavaAt) {
        this.zadnjaPrijavaAt = zadnjaPrijavaAt;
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

    public void setLozinkaHash(String lozinkaHash) {
        this.lozinkaHash = lozinkaHash;
    }

    public String getLozinkaHash() {
        return lozinkaHash;
    }


}
