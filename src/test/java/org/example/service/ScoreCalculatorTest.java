package org.example.service;

import org.example.model.Kriterij;
import org.example.model.SkalaInterval;
import org.example.model.TipKriterija;
import org.example.service.ScoreCalculator.Input;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoreCalculatorTest {
    private static final List<SkalaInterval> INCOME_BANDS = List.of(
            band(1, "0.0000", "300.0000", "30"),
            band(2, "300.0001", "600.0000", "20.50"),
            band(3, "600.0001", "1200.0000", "10"),
            band(4, "1500.0000", "1500.0000", "5"));

    @ParameterizedTest(name = "{0} × {1}, maksimum {2} → {3}")
    @CsvSource(textBlock = """
            -1,             5,             50,        0.00
             0,             5,             50,        0.00
             9.75,          0,             50,        0.00
             8.75,          2.5,           50,       21.88
             8.25,          1.2345,        50,       10.18
             1,             1.0049,        50,        1.00
             1,             1.0050,        50,        1.01
             1,             1.0051,        50,        1.01
             8.99,          2,             18,       17.98
             9,             2,             18,       18.00
             9.01,          2,             18,       18.00
             9.50,          5,             42.75,    42.75
             9.50,          5,              0,        0.00
            9999999999.9999, 99999999.9999, 999999.99, 999999.99
            """)
    void formulaMultipliesBeforeRoundingAndLimitsPoints(BigDecimal number, BigDecimal coefficient,
                                                        BigDecimal max, BigDecimal expected) {
        var criterion = new Kriterij(1L, null, "Prosjek", null, TipKriterija.FORMULA, "PROSJEK_OCJENA",
                coefficient, null, max, true);

        assertEquals(expected, ScoreCalculator.points(criterion, List.of(), Input.of(number)));
    }

    @ParameterizedTest(name = "Prihod {0} → {1} bodova")
    @CsvSource(textBlock = """
              -0.0001,  0.00
               0,      30.00
             299.9999, 30.00
             300,      30.00
             300.0001, 20.50
             450.25,   20.50
             600.00,   20.50
             600.0001, 10.00
            1200,      10.00
            1200.0001,  0.00
            1499.9999,  0.00
            1500,       5.00
            1500.0001,  0.00
            """)
    void scaleIncludesBothEndpointsAndSingleValuesButNotGaps(BigDecimal income, BigDecimal expected) {
        assertEquals(expected, ScoreCalculator.points(scale("30"), INCOME_BANDS, Input.of(income)));
    }

    @Test
    void emptyScaleAndMissingInputsGiveZeroEvenWhenTheFirstBandIncludesZero() {
        var formula = new Kriterij(1L, null, "Prosjek", null, TipKriterija.FORMULA, "PROSJEK_OCJENA",
                BigDecimal.TEN, null, BigDecimal.TEN, true);
        var zero = new BigDecimal("0.00");

        assertEquals(zero, ScoreCalculator.points(scale("30"), List.of(), Input.of(BigDecimal.ZERO)));
        assertEquals(zero, ScoreCalculator.points(scale("30"), INCOME_BANDS, Input.NONE));
        assertEquals(zero, ScoreCalculator.points(formula, List.of(), Input.NONE));
        assertEquals(zero, ScoreCalculator.points(yesNo("20"), List.of(), Input.NONE));
    }

    @Test
    void yesNoAwardsTheFixedAmountOnlyForAnAffirmativeAnswer() {
        var criterion = yesNo("20");
        assertEquals(new BigDecimal("12.50"), ScoreCalculator.points(criterion, List.of(), Input.of(true)));
        assertEquals(new BigDecimal("0.00"), ScoreCalculator.points(criterion, List.of(), Input.of(false)));
    }

    @ParameterizedTest
    @CsvSource({"-1, 0.00", "0, 0.00", "0.0001, 12.50", "2, 12.50"})
    void numericYesNoInputMustBePositiveAndNeverMultipliesTheAward(BigDecimal value, BigDecimal expected) {
        assertEquals(expected, ScoreCalculator.points(yesNo("20"), List.of(), Input.of(value)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "7.25"})
    void calculatorEnforcesMaximumEvenIfStoredBandOrFixedPointsExceedIt(String maximum) {
        var expected = new BigDecimal(maximum);
        assertEquals(expected, ScoreCalculator.points(scale(maximum), INCOME_BANDS, Input.of(BigDecimal.ONE)));
        assertEquals(expected, ScoreCalculator.points(yesNo(maximum), List.of(), Input.of(true)));
    }

    private static Kriterij scale(String max) {
        return new Kriterij(1L, null, "Prihod", null, TipKriterija.SKALA, "PRIHOD_PO_CLANU",
                null, null, new BigDecimal(max), true);
    }

    private static Kriterij yesNo(String max) {
        return new Kriterij(1L, null, "Status", null, TipKriterija.DA_NE, "BORACKA_KATEGORIJA",
                null, new BigDecimal("12.50"), new BigDecimal(max), true);
    }

    private static SkalaInterval band(long id, String from, String to, String points) {
        return new SkalaInterval(id, 1, new BigDecimal(from), new BigDecimal(to), new BigDecimal(points));
    }
}
