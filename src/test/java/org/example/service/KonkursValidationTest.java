package org.example.service;

import org.example.model.IzvorBodovanja;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.Kriterij;
import org.example.model.RequiredDocument;
import org.example.model.SkalaInterval;
import org.example.model.TipKriterija;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KonkursValidationTest {

    private static final Map<String, IzvorBodovanja> SOURCES = Map.of(
            "PROSJEK_OCJENA", new IzvorBodovanja("PROSJEK_OCJENA", "Prosjek ocjena", "BROJ", "SISTEM"),
            "BORACKA_KATEGORIJA", new IzvorBodovanja("BORACKA_KATEGORIJA", "Boračka kategorija", "BOOL", "UNOS"));

    private static KonkursInputs.Competition competition(String year, LocalDate from, LocalDate to,
                                                         LocalDate supplement, LocalDate appeals) {
        return new KonkursInputs.Competition("Konkurs 2026/2027", year, "", "50000", "20", from, to,
                supplement, appeals);
    }

    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D2 = LocalDate.of(2026, 12, 31);

    @Test
    void validCompetitionIsConverted() {
        Konkurs result = KonkursValidation.competition(competition("2026/2027", D1, D2, null, null));
        assertEquals("2026/2027", result.getAkademskaGodina());
        assertEquals(new BigDecimal("50000"), result.getUkupanBudzet());
        assertEquals(20L, result.getBrojStipendija());
        assertNull(result.getRokDopune());
    }

    @Test
    void academicYearMustBeConsecutive() {
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.academicYear("2026-2027"));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.academicYear("2026/2028"));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.academicYear(""));
        assertEquals("2027/2028", KonkursValidation.academicYear(" 2027/2028 "));
    }

    @Test
    void datesMustBeInOrder() {
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.competition(competition("2026/2027", D2, D1, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.competition(competition("2026/2027", D1, D2, D1, null)));
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.competition(competition("2026/2027", D1, D2, null, D1)));
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.competition(competition("2026/2027", null, D2, null, null)));
    }

    @Test
    void budgetAndCountMustBePositive() {
        var badBudget = new KonkursInputs.Competition("K", "2026/2027", "", "0", "5", D1, D2, null, null);
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.competition(badBudget));
        var badCount = new KonkursInputs.Competition("K", "2026/2027", "", "100", "0", D1, D2, null, null);
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.competition(badCount));
        var comma = new KonkursInputs.Competition("K", "2026/2027", "", "1000,50", "5", D1, D2, null, null);
        assertEquals(new BigDecimal("1000.50"), KonkursValidation.competition(comma).getUkupanBudzet());
    }

    @Test
    void categoryQuotaAndAverage() {
        Kategorija ok = KonkursValidation.category(new KonkursInputs.Category("Deficitarna", "", "5", "8,5", true), 1);
        assertEquals(5L, ok.getKvotaStipendija());
        assertEquals(new BigDecimal("8.5"), ok.getMinProsjek());
        assertNull(KonkursValidation.category(new KonkursInputs.Category("A", "", "1", "", true), 1).getMinProsjek());
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.category(new KonkursInputs.Category("A", "", "0", "", true), 1));
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.category(new KonkursInputs.Category("A", "", "1", "11", true), 1));
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.category(new KonkursInputs.Category("A", "", "1", "0.5", true), 1));
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.category(new KonkursInputs.Category(" ", "", "1", "", true), 1));
    }

    private static KonkursInputs.Criterion criterion(TipKriterija type, String source, String coefficient,
                                                     String fixed, String max) {
        return new KonkursInputs.Criterion(null, "Kriterij", "", type, source, coefficient, fixed, max, true);
    }

    @Test
    void formulaNeedsCoefficientAndNumericSource() {
        Kriterij k = KonkursValidation.criterion(
                criterion(TipKriterija.FORMULA, "PROSJEK_OCJENA", "10", "", "50"), 1, SOURCES);
        assertEquals(new BigDecimal("10"), k.getKoeficijent());
        assertNull(k.getFiksniBodovi());
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(
                criterion(TipKriterija.FORMULA, "PROSJEK_OCJENA", "", "", "50"), 1, SOURCES));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(
                criterion(TipKriterija.FORMULA, "BORACKA_KATEGORIJA", "10", "", "50"), 1, SOURCES));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "99999999.9999, 999999.99"})
    void formulaAcceptsLimitsOfCoefficientAndMaximum(String coefficient, String maximum) {
        var input = criterion(TipKriterija.FORMULA, "PROSJEK_OCJENA", coefficient, "", maximum);
        var result = KonkursValidation.criterion(input, 1, SOURCES);
        assertEquals(new BigDecimal(coefficient), result.getKoeficijent());
        assertEquals(new BigDecimal(maximum), result.getMaxBodova());
    }

    @ParameterizedTest
    @CsvSource({"-0.0001, 50", "100000000, 50", "1.00001, 50", "1, -0.01", "1, 1000000", "1, 50.001"})
    void formulaRejectsOutOfRangeOrOverpreciseValues(String coefficient, String maximum) {
        var input = criterion(TipKriterija.FORMULA, "PROSJEK_OCJENA", coefficient, "", maximum);
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(input, 1, SOURCES));
    }

    @Test
    void yesNoNeedsBooleanSourceAndFixedPointsWithinMax() {
        Kriterij k = KonkursValidation.criterion(
                criterion(TipKriterija.DA_NE, "BORACKA_KATEGORIJA", "", "15", "20"), 1, SOURCES);
        assertEquals(new BigDecimal("15"), k.getFiksniBodovi());
        assertNull(k.getKoeficijent());
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(
                criterion(TipKriterija.DA_NE, "BORACKA_KATEGORIJA", "", "25", "20"), 1, SOURCES));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(
                criterion(TipKriterija.DA_NE, "PROSJEK_OCJENA", "", "5", "20"), 1, SOURCES));
    }

    @Test
    void fixedPointsCanEqualTheMaximumButCannotExceedItByOneCent() {
        var exact = criterion(TipKriterija.DA_NE, "BORACKA_KATEGORIJA", "", "12.50", "12.50");
        assertEquals(new BigDecimal("12.50"), KonkursValidation.criterion(exact, 1, SOURCES).getFiksniBodovi());
        var above = criterion(TipKriterija.DA_NE, "BORACKA_KATEGORIJA", "", "12.51", "12.50");
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(above, 1, SOURCES));
    }

    @Test
    void scaleHasNeitherCoefficientNorFixedPoints() {
        Kriterij k = KonkursValidation.criterion(
                criterion(TipKriterija.SKALA, "PROSJEK_OCJENA", "7", "7", "30"), 1, SOURCES);
        assertNull(k.getKoeficijent());
        assertNull(k.getFiksniBodovi());
    }

    @Test
    void unknownSourceOrMissingTypeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(
                criterion(TipKriterija.SKALA, "NEMA", "", "", "30"), 1, SOURCES));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(
                criterion(null, "PROSJEK_OCJENA", "", "", "30"), 1, SOURCES));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.criterion(
                criterion(TipKriterija.SKALA, "", "", "", "30"), 1, SOURCES));
    }

    @Test
    void scaleBandValidationAndOverlap() {
        var max = new BigDecimal("30");
        var band = KonkursValidation.scaleBand("8", "8,99", "10", max);
        assertEquals(new BigDecimal("8.99"), band.to());
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.scaleBand("9", "8", "10", max));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.scaleBand("1", "2", "31", max));

        List<SkalaInterval> existing = List.of(
                new SkalaInterval(1, 5, new BigDecimal("6"), new BigDecimal("7.99"), new BigDecimal("5")));
        assertDoesNotThrow(() -> KonkursValidation.requireNoOverlap(existing, band));
        var overlapping = KonkursValidation.scaleBand("7,5", "9", "10", max);
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.requireNoOverlap(existing, overlapping));
        var touching = KonkursValidation.scaleBand("7,99", "9", "10", max);
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.requireNoOverlap(existing, touching));
    }

    @Test
    void scaleAcceptsSingleValuesAndTheSmallestPossibleSeparationBetweenIntervals() {
        var max = new BigDecimal("12.50");
        var first = KonkursValidation.scaleBand("0", "0", "0", max);
        var next = KonkursValidation.scaleBand("0.0001", "9999999999.9999", "12.50", max);
        var existing = new SkalaInterval(1, 5, first.from(), first.to(), first.points());
        assertDoesNotThrow(() -> KonkursValidation.requireNoOverlap(List.of(existing), next));
        assertEquals(max, next.points());
    }

    @ParameterizedTest
    @CsvSource({"-0.0001, 1, 5", "0, 10000000000, 5", "0.00001, 1, 5", "0, 1.00001, 5",
                "0, 1, -0.01", "0, 1, 12.51", "0, 1, 1.001"})
    void scaleRejectsOutOfRangeOrOverpreciseValues(String from, String to, String points) {
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.scaleBand(from, to, points, new BigDecimal("12.50")));
    }

    @ParameterizedTest
    @CsvSource({"1, 6.0000", "6, 6", "7, 7", "8, 8", "5, 9"})
    void scaleRejectsSharedEndpointsAndContainedIntervals(String from, String to) {
        var existing = new SkalaInterval(1, 5, new BigDecimal("6"), new BigDecimal("8"), BigDecimal.ONE);
        var candidate = KonkursValidation.scaleBand(from, to, "5", BigDecimal.TEN);
        assertThrows(IllegalArgumentException.class,
                () -> KonkursValidation.requireNoOverlap(List.of(existing), candidate));
    }

    @Test
    void pdfLimitCanBeStricterButNeverHigherThanTenMegabytes() {
        for (String value : List.of("", "10", "10,0")) {
            var input = new KonkursInputs.Requirement(null, 3, true, "", "", null, value, null, "", true);
            assertEquals(10L * 1024 * 1024, KonkursValidation.requirement(input, 9).pdfLimitBytes());
        }
        for (String value : List.of("0", "-1", "0,01", "10,1", "100")) {
            var input = new KonkursInputs.Requirement(null, 3, true, "", "", null, value, null, "", true);
            assertThrows(IllegalArgumentException.class, () -> KonkursValidation.requirement(input, 9));
        }
    }

    @Test
    void requirementDefaultsAndLimits() {
        var in = new KonkursInputs.Requirement(null, 3, true, "", "", null, "2", null, "", true);
        RequiredDocument result = KonkursValidation.requirement(in, 9);
        assertEquals(2L * 1024 * 1024, result.getMaksimalnoBajta());
        assertNull(result.getGodinaOd());
        assertEquals(org.example.model.OdnosiSeNa.STUDENT, result.getOdnosiSeNa());

        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.requirement(
                new KonkursInputs.Requirement(null, null, true, "", "", null, "", null, "", true), 9));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.requirement(
                new KonkursInputs.Requirement(null, 3, true, "3", "2", null, "", null, "", true), 9));
        assertThrows(IllegalArgumentException.class, () -> KonkursValidation.requirement(
                new KonkursInputs.Requirement(null, 3, true, "0", "", null, "", null, "", true), 9));
    }
}

