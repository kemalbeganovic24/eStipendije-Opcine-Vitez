package org.example.service;

import org.example.model.CiklusStudija;
import org.example.model.OdnosiSeNa;
import org.example.model.TipKriterija;

import java.time.LocalDate;

/**
 * Sirovi unos s ekrana. Brojevi dolaze kao tekst, a provjerava ih {@link KonkursValidation},
 * da poruke o greškama budu razumljive korisniku.
 */
public final class KonkursInputs {

    private KonkursInputs() {
    }

    /** Datumi su lokalni (Sarajevo); servis ih pretvara u UTC. Početak je 00:00, a rokovi traju do 23:59:59. */
    public record Competition(String naziv, String akademskaGodina, String opis, String budzet,
                              String brojStipendija, LocalDate datumOd, LocalDate datumDo,
                              LocalDate rokDopune, LocalDate rokZalbi) {
    }

    public record Category(String naziv, String opis, String kvota, String minProsjek, boolean aktivna) {
        public long parsedQuota() {
            return KonkursValidation.integer(kvota, "Kvota za " + naziv, 1, 100_000);
        }
    }

    /** kategorijaId je null kad kriterij vrijedi za cijeli konkurs. */
    public record Criterion(Long kategorijaId, String naziv, String opis, TipKriterija tip, String izvorSifra,
                            String koeficijent, String fiksniBodovi, String maxBodova, boolean aktivan) {
    }

    /** Prazno polje koristi podrazumijevani limit PDF-a. */
    public record Requirement(Long kategorijaId, Integer tipDokumentaId, boolean obavezan, String godinaOd,
                              String godinaDo, CiklusStudija ciklus, String maxMb, OdnosiSeNa odnosiSeNa,
                              String napomena, boolean aktivan) {
    }
}
