
package org.example.model;

public class RequiredDocument {
    public static final int MAX_PDF_MB = 10;
    public static final long MAX_PDF_BYTES = MAX_PDF_MB * 1024L * 1024L;

    private Long id;
    private Long konkursId;
    private Long kategorijaId;
    private Integer tipDokumentaId;
    private boolean obavezan = true;
    private Integer godinaOd;
    private Integer godinaDo;
    private CiklusStudija ciklusStudija;
    private Long maksimalnoBajta;
    private OdnosiSeNa odnosiSeNa = OdnosiSeNa.STUDENT;
    private String napomena;
    private boolean aktivan = true;
    public RequiredDocument() {}

    public boolean isUslovan() {
        return !obavezan && napomena != null && napomena.startsWith("Uslovno:");
    }

    public RequiredDocument(Long konkursId, Long kategorijaId, Integer tipDokumentaId, boolean obavezan, Integer godinaOd, Integer godinaDo, CiklusStudija ciklusStudija, Long maksimalnoBajta, OdnosiSeNa odnosiSeNa, String napomena, boolean aktivan) {
        this.konkursId = konkursId;
        this.kategorijaId = kategorijaId;
        this.tipDokumentaId = tipDokumentaId;
        this.obavezan = obavezan;
        this.godinaOd = godinaOd;
        this.godinaDo = godinaDo;
        this.ciklusStudija = ciklusStudija;
        this.maksimalnoBajta = maksimalnoBajta;
        this.odnosiSeNa = odnosiSeNa;
        this.napomena = napomena;
        this.aktivan = aktivan;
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

    public Long getKategorijaId() {
        return kategorijaId;
    }

    public void setKategorijaId(Long kategorijaId) {
        this.kategorijaId = kategorijaId;
    }

    public Integer getTipDokumentaId() {
        return tipDokumentaId;
    }

    public void setTipDokumentaId(Integer tipDokumentaId) {
        this.tipDokumentaId = tipDokumentaId;
    }

    public boolean isObavezan() {
        return obavezan;
    }

    public void setObavezan(boolean obavezan) {
        this.obavezan = obavezan;
    }

    public Integer getGodinaOd() {
        return godinaOd;
    }

    public void setGodinaOd(Integer godinaOd) {
        this.godinaOd = godinaOd;
    }

    public Integer getGodinaDo() {
        return godinaDo;
    }

    public void setGodinaDo(Integer godinaDo) {
        this.godinaDo = godinaDo;
    }

    public CiklusStudija getCiklusStudija() {
        return ciklusStudija;
    }

    public void setCiklusStudija(CiklusStudija ciklusStudija) {
        this.ciklusStudija = ciklusStudija;
    }

    public Long getMaksimalnoBajta() {
        return maksimalnoBajta;
    }

    public long pdfLimitBytes() {
        return maksimalnoBajta == null ? MAX_PDF_BYTES : Math.min(maksimalnoBajta, MAX_PDF_BYTES);
    }

    public void setMaksimalnoBajta(Long maksimalnoBajta) {
        this.maksimalnoBajta = maksimalnoBajta;
    }

    public OdnosiSeNa getOdnosiSeNa() {
        return odnosiSeNa;
    }

    public void setOdnosiSeNa(OdnosiSeNa odnosiSeNa) {
        this.odnosiSeNa = odnosiSeNa;
    }

    public String getNapomena() {
        return napomena;
    }

    public void setNapomena(String napomena) {
        this.napomena = napomena;
    }

    public boolean isAktivan() {
        return aktivan;
    }

    public void setAktivan(boolean aktivan) {
        this.aktivan = aktivan;
    }
}
