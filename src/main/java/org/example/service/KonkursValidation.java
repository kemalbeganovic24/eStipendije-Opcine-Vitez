package org.example.service;

import org.example.model.IzvorBodovanja;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Kriterij;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.SkalaInterval;
import org.example.model.StatusKonkursa;
import org.example.model.TipKriterija;
import org.example.util.DateTimes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Provjere unosa za konkurse. Pravila prate ograničenja u db/schema.sql, ali su ovdje da korisnik dobije jasnu
 * poruku prije nego što baza odbije zapis. Klasa ne dira bazu.
 */
final class KonkursValidation {

    private static final Pattern ACADEMIC_YEAR = Pattern.compile("(\\d{4})/(\\d{4})");
    private static final BigDecimal MAX_MONEY = new BigDecimal("999999999999.99");
    private static final BigDecimal MAX_POINTS = new BigDecimal("999999.99");
    private static final BigDecimal MAX_COEFFICIENT = new BigDecimal("99999999.9999");
    private static final BigDecimal MAX_SCALE_VALUE = new BigDecimal("9999999999.9999");

    private KonkursValidation() {
    }

    static Konkurs competition(KonkursInputs.Competition in) {
        if (in == null) {
            throw new IllegalArgumentException("Podaci konkursa su obavezni.");
        }
        String name = AccountValidation.required(in.naziv(), "Naziv konkursa", 255);
        String year = academicYear(in.akademskaGodina());
        String description = AccountValidation.optional(in.opis(), "Opis", 5000);
        BigDecimal budget = decimal(in.budzet(), "Ukupni budžet", new BigDecimal("0.01"), MAX_MONEY, 2);
        long count = integer(in.brojStipendija(), "Broj stipendija", 1, 1_000_000);

        LocalDate from = in.datumOd();
        LocalDate to = in.datumDo();
        if (from == null) {
            throw new IllegalArgumentException("Odaberite datum početka konkursa.");
        }
        if (to == null) {
            throw new IllegalArgumentException("Odaberite datum završetka konkursa.");
        }
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("Datum završetka ne može biti prije datuma početka.");
        }
        if (in.rokDopune() != null && in.rokDopune().isBefore(to)) {
            throw new IllegalArgumentException("Rok za dopunu ne može biti prije završetka konkursa.");
        }
        if (in.rokZalbi() != null && in.rokZalbi().isBefore(to)) {
            throw new IllegalArgumentException("Rok za žalbe ne može biti prije završetka konkursa.");
        }

        Konkurs competition = new Konkurs();
        competition.setNaziv(name);
        competition.setAkademskaGodina(year);
        competition.setOpis(description);
        competition.setUkupanBudzet(budget);
        competition.setBrojStipendija(count);
        competition.setDatumOd(DateTimes.startOfDayUtc(from));
        competition.setDatumDo(DateTimes.endOfDayUtc(to));
        competition.setRokDopune(DateTimes.endOfDayUtc(in.rokDopune()));
        competition.setRokZalbi(DateTimes.endOfDayUtc(in.rokZalbi()));
        competition.setStatus(StatusKonkursa.NACRT);
        return competition;
    }

    static String academicYear(String value) {
        String normalized = AccountValidation.required(value, "Akademska godina", 9);
        Matcher matcher = ACADEMIC_YEAR.matcher(normalized);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Akademska godina mora biti u obliku 2026/2027.");
        }
        int first = Integer.parseInt(matcher.group(1));
        int second = Integer.parseInt(matcher.group(2));
        if (first < 2000 || first > 2100 || second != first + 1) {
            throw new IllegalArgumentException("Akademska godina mora biti u obliku 2026/2027 (uzastopne godine).");
        }
        return normalized;
    }

    static Kategorija category(KonkursInputs.Category in, long competitionId) {
        if (in == null) {
            throw new IllegalArgumentException("Podaci kategorije su obavezni.");
        }
        String name = AccountValidation.required(in.naziv(), "Naziv kategorije", 150);
        String description = AccountValidation.optional(in.opis(), "Opis", 2000);
        long quota = integer(in.kvota(), "Kvota stipendija", 1, 100_000);
        BigDecimal minAverage = null;
        if (in.minProsjek() != null && !in.minProsjek().isBlank()) {
            minAverage = decimal(in.minProsjek(), "Minimalni prosjek", new BigDecimal("1.00"),
                    new BigDecimal("10.00"), 2);
        }
        return new Kategorija(competitionId, name, description, quota, minAverage, in.aktivna());
    }

    /**
     * @param sources šifrarnik izvora (šifra → izvor), da se provjeri postoji li izvor i odgovara li tipu kriterija
     */
    static Kriterij criterion(KonkursInputs.Criterion in, long competitionId, Map<String, IzvorBodovanja> sources) {
        if (in == null) {
            throw new IllegalArgumentException("Podaci kriterija su obavezni.");
        }
        String name = AccountValidation.required(in.naziv(), "Naziv kriterija", 150);
        String description = AccountValidation.optional(in.opis(), "Opis", 2000);
        TipKriterija type = in.tip();
        if (type == null) {
            throw new IllegalArgumentException("Odaberite tip kriterija.");
        }
        if (in.izvorSifra() == null || in.izvorSifra().isBlank()) {
            throw new IllegalArgumentException("Odaberite izvor podatka.");
        }
        IzvorBodovanja source = sources.get(in.izvorSifra());
        if (source == null) {
            throw new IllegalArgumentException("Odabrani izvor podatka ne postoji.");
        }
        String expected = type == TipKriterija.DA_NE ? "BOOL" : "BROJ";
        if (!expected.equals(source.tipVrijednosti())) {
            throw new IllegalArgumentException("Izvor „" + source.naziv() + "” ne odgovara tipu kriterija "
                    + typeLabel(type) + ".");
        }
        BigDecimal max = decimal(in.maxBodova(), "Maksimalni bodovi", BigDecimal.ZERO, MAX_POINTS, 2);

        BigDecimal coefficient = null;
        BigDecimal fixed = null;
        switch (type) {
            case FORMULA -> coefficient = decimal(in.koeficijent(), "Koeficijent", BigDecimal.ZERO,
                    MAX_COEFFICIENT, 4);
            case DA_NE -> fixed = decimal(in.fiksniBodovi(), "Bodovi za „Da”", BigDecimal.ZERO, max, 2);
            case SKALA -> {
                // intervali se unose posebno, nakon spremanja kriterija
            }
        }
        return new Kriterij(competitionId, in.kategorijaId(), name, description, type, in.izvorSifra(),
                coefficient, fixed, max, in.aktivan());
    }

    static String typeLabel(TipKriterija type) {
        return switch (type) {
            case FORMULA -> "formula";
            case SKALA -> "skala";
            case DA_NE -> "da/ne";
        };
    }

    record ScaleBand(BigDecimal from, BigDecimal to, BigDecimal points) {
    }

    static ScaleBand scaleBand(String from, String to, String points, BigDecimal criterionMax) {
        BigDecimal low = decimal(from, "Vrijednost „od”", BigDecimal.ZERO, MAX_SCALE_VALUE, 4);
        BigDecimal high = decimal(to, "Vrijednost „do”", BigDecimal.ZERO, MAX_SCALE_VALUE, 4);
        if (high.compareTo(low) < 0) {
            throw new IllegalArgumentException("Vrijednost „do” ne može biti manja od vrijednosti „od”.");
        }
        BigDecimal value = decimal(points, "Bodovi", BigDecimal.ZERO, criterionMax, 2);
        return new ScaleBand(low, high, value);
    }

    /** Intervali se ne smiju preklapati (granice su obostrano uključene). */
    static void requireNoOverlap(List<SkalaInterval> existing, ScaleBand band) {
        for (SkalaInterval other : existing) {
            boolean separated = band.to().compareTo(other.odVrijednost()) < 0
                    || band.from().compareTo(other.doVrijednost()) > 0;
            if (!separated) {
                throw new IllegalArgumentException("Interval se preklapa s postojećim intervalom "
                        + other.odVrijednost().stripTrailingZeros().toPlainString() + " – "
                        + other.doVrijednost().stripTrailingZeros().toPlainString() + ".");
            }
        }
    }

    static RequiredDocument requirement(KonkursInputs.Requirement in, long competitionId) {
        if (in == null) {
            throw new IllegalArgumentException("Podaci zahtjeva su obavezni.");
        }
        if (in.tipDokumentaId() == null) {
            throw new IllegalArgumentException("Odaberite tip dokumenta.");
        }
        Integer yearFrom = optionalInteger(in.godinaOd(), "Godina studija od", 1, 8);
        Integer yearTo = optionalInteger(in.godinaDo(), "Godina studija do", 1, 8);
        if (yearFrom != null && yearTo != null && yearTo < yearFrom) {
            throw new IllegalArgumentException("Godina „do” ne može biti manja od godine „od”.");
        }
        Long maxBytes = null;
        if (in.maxMb() != null && !in.maxMb().isBlank()) {
            BigDecimal mb = decimal(in.maxMb(), "Najveća veličina (MB)", new BigDecimal("0.1"),
                    BigDecimal.valueOf(RequiredDocument.MAX_PDF_MB), 1);
            maxBytes = mb.multiply(BigDecimal.valueOf(1024L * 1024L)).longValue();
        }
        OdnosiSeNa target = in.odnosiSeNa() == null ? OdnosiSeNa.STUDENT : in.odnosiSeNa();
        String note = AccountValidation.optional(in.napomena(), "Napomena", 255);
        return new RequiredDocument(competitionId, in.kategorijaId(), in.tipDokumentaId(), in.obavezan(),
                yearFrom, yearTo, in.ciklus(), maxBytes, target, note, in.aktivan());
    }

    // ---- brojevi ----

    static BigDecimal decimal(String text, String label, BigDecimal min, BigDecimal max, int maxScale) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Popunite polje „" + label + "”.");
        }
        String normalized = text.strip().replace(',', '.');
        BigDecimal value;
        try {
            value = new BigDecimal(normalized);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Polje „" + label + "” mora biti broj.");
        }
        if (value.stripTrailingZeros().scale() > maxScale) {
            throw new IllegalArgumentException("Polje „" + label + "” smije imati najviše " + maxScale
                    + (maxScale == 1 ? " decimalu." : " decimale."));
        }
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw new IllegalArgumentException("Polje „" + label + "” mora biti između "
                    + min.stripTrailingZeros().toPlainString() + " i " + max.stripTrailingZeros().toPlainString()
                    + ".");
        }
        return value;
    }

    static long integer(String text, String label, long min, long max) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Popunite polje „" + label + "”.");
        }
        long value;
        try {
            value = Long.parseLong(text.strip());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Polje „" + label + "” mora biti cijeli broj.");
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException("Polje „" + label + "” mora biti između " + min + " i " + max + ".");
        }
        return value;
    }

    static Integer optionalInteger(String text, String label, int min, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return (int) integer(text, label, min, max);
    }
}
