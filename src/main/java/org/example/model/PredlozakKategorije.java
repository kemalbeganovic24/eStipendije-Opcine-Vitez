package org.example.model;

import java.util.List;

/** Kategorije iz prijavnih obrazaca Općine Vitez za 2025/2026. godinu. */
public enum PredlozakKategorije {
    BB1("Učenici generacije srednje škole (prva godina)", false,
            "Za učenike generacije srednje škole na prvoj godini studija."),
    BB2("Studenti romske populacije", false,
            "Za redovne studente romske populacije."),
    BB3("Studenti bez oba roditelja", false,
            "Za redovne studente koji su izgubili oba roditelja."),
    BB4("Studenti s invalidnošću 90% ili 100%", false,
            "Za studente s utvrđenim stepenom invalidnosti od 90% ili 100%."),
    A("Visok prosjek ocjena", true,
            "Za studente druge i viših godina s visokim prosjekom ocjena."),
    B("Deficitarna zanimanja", true,
            "Za studente svih godina čije je zanimanje na listi deficitarnih zanimanja za ovaj konkurs."),
    C("Slabiji socioekonomski status", true,
            "Za studente slabijeg socioekonomskog statusa. U obzir se uzimaju primanja po članu domaćinstva.");

    private final String naslov;
    private final boolean uzBodovanje;
    private final String opis;

    PredlozakKategorije(String naslov, boolean uzBodovanje, String opis) {
        this.naslov = naslov;
        this.uzBodovanje = uzBodovanje;
        this.opis = opis;
    }

    public String naziv() {
        return name() + " – " + naslov;
    }

    public String grupa() {
        return uzBodovanje ? "Uz bodovanje" : "Bez bodovanja";
    }

    public String opis() {
        return grupa() + ". " + opis;
    }

    public boolean postojiU(List<Kategorija> kategorije) {
        return kategorije.stream().map(Kategorija::getNaziv)
                .anyMatch(postojeci -> naziv().equalsIgnoreCase(postojeci) || naslov.equalsIgnoreCase(postojeci));
    }
}
