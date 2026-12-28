package org.example.model;

import java.util.ArrayList;
import java.util.List;

/** Matrica iz prijavnih obrazaca 2025/2026. Koristi postojeće šifre iz db/schema.sql. */
public enum DokumentObrasca {
    LICNA_KARTA("CIPS-ova lična karta", "Kopija CIPS-ove lične karte."),
    POTVRDA_STUDIRANJA("Potvrda o redovnom studiranju", "Status redovnog studenta i godina studija. Original ili ovjerena kopija."),
    PRIJAVNI_OBRAZAC("Prijavni obrazac", "Popunjen i potpisan prijavni obrazac."),
    ZIRO_RACUN("Žiro račun", "Kopija žiro računa otvorenog u banci u BiH (KM)."),
    DIPLOMA_GENERACIJE("Diploma učenika generacije", "Kopija diplome učenika generacije."),
    DIPLOMA_SREDNJA("Diploma srednje škole", "Kopija diplome završnog razreda srednje škole."),
    SMRTNI_LIST("Smrtni listovi oba roditelja", "Priložite kopije smrtnih listova oba roditelja."),
    INVALIDITET("Rješenje o invalidnosti", "Kopija rješenja o invalidnosti."),
    UVJERENJE_CSR("Uvjerenje Centra za socijalni rad", "Original uvjerenja o procentu invalidnosti, ne stariji od šest mjeseci."),
    UVJERENJE_OCJENE("Potvrda o prosjeku ocjena", "Prosjek ocjena iz prethodnih godina studija. Original ili ovjerena kopija."),
    KUCNA_LISTA("Kućna lista", "Original ili ovjerena kopija."),
    DOKAZ_PRIMANJA("Dokaz o primanjima člana domaćinstva",
            "Prema statusu člana priložite potvrdu o prosječnoj plati za posljednja tri mjeseca, potvrdu s biroa, dokaz o visini penzije ili potvrdu MIO/PIO za ostale nezaposlene punoljetne članove."),
    POTVRDA_SKOL("Potvrda o školovanju brata ili sestre", "Ako se brat ili sestra školuju. Original ili ovjerena kopija.", false),
    INVALIDNOST_STUDENTA("Potvrda o invalidnosti studenta", "Za invalidnost od 60% i više. Original ili ovjerena kopija.", false),
    INVALIDNOST_CLANA_PORODICE("Potvrda o invalidnosti nezaposlenog člana porodice",
            "Za nezaposlenog člana porodice s invalidnošću od 60% i više. Original ili ovjerena kopija.", false),
    PORODICA_POGINULOG_BRANIOCA("Potvrda o pripadnosti porodici poginulih branilaca i šehida",
            "Ako pripadate porodici poginulog branioca ili šehida. Original.", false),
    DEMOBILISANI_BRANILAC("Potvrda o statusu demobilisanog branioca",
            "Ako je član porodice demobilisani branilac. Original ili ovjerena kopija.", false);

    private final String naziv;
    private final String napomena;
    private final boolean obavezan;

    DokumentObrasca(String naziv, String napomena) {
        this(naziv, napomena, true);
    }

    DokumentObrasca(String naziv, String napomena, boolean obavezan) {
        this.naziv = naziv;
        this.napomena = napomena;
        this.obavezan = obavezan;
    }

    public String naziv() { return naziv; }
    public boolean obavezan() { return obavezan; }

    public RequiredDocument zahtjev(long konkursId, long kategorijaId, int tipId) {
        return new RequiredDocument(konkursId, kategorijaId, tipId, obavezan, null, null, null, null,
                this == DOKAZ_PRIMANJA ? OdnosiSeNa.CLAN_DOMACINSTVA : OdnosiSeNa.STUDENT,
                obavezan ? napomena : "Uslovno: " + napomena, true);
    }

    public static List<DokumentObrasca> zaKategoriju(PredlozakKategorije kategorija) {
        var dokumenti = new ArrayList<>(List.of(LICNA_KARTA, POTVRDA_STUDIRANJA, PRIJAVNI_OBRAZAC, ZIRO_RACUN));
        dokumenti.addAll(switch (kategorija) {
            case BB1 -> List.of(DIPLOMA_GENERACIJE);
            case BB2 -> List.of(DIPLOMA_SREDNJA);
            case BB3 -> List.of(DIPLOMA_SREDNJA, SMRTNI_LIST);
            case BB4 -> List.of(DIPLOMA_SREDNJA, INVALIDITET, UVJERENJE_CSR);
            case A, B -> List.of(UVJERENJE_OCJENE, PORODICA_POGINULOG_BRANIOCA, DEMOBILISANI_BRANILAC);
            case C -> List.of(KUCNA_LISTA, DOKAZ_PRIMANJA, POTVRDA_SKOL, INVALIDNOST_STUDENTA,
                    INVALIDNOST_CLANA_PORODICE, PORODICA_POGINULOG_BRANIOCA, DEMOBILISANI_BRANILAC);
        });
        return List.copyOf(dokumenti);
    }
}
