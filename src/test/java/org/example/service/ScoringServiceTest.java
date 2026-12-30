package org.example.service;

import org.example.model.HouseholdMember;
import org.example.model.HouseholdMember.Income;
import org.example.model.HouseholdMember.IncomeType;
import org.example.model.HouseholdMember.MemberStatus;
import org.example.model.HouseholdMember.Relation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoringServiceTest {
    private static final HouseholdMember STUDENT = new HouseholdMember(
            1, "Student", Relation.STUDENT, 2004, MemberStatus.STUDENT_UCENIK, true, List.of());

    @Test
    void memberWithoutIncomeContributesZero() {
        assertEquals(new BigDecimal("0.00"), ScoringService.incomePerMember(List.of(STUDENT)));
    }

    @Test
    void incomeIncludesEverySourceAndDividesByAllMembersRoundingHalfUp() {
        var mother = new HouseholdMember(2, "Majka", Relation.MAJKA, 1980, MemberStatus.ZAPOSLEN, false,
                List.of(new Income(IncomeType.PLATA, null, new BigDecimal("400.00")),
                        new Income(IncomeType.HONORAR, null, new BigDecimal("200.01"))));

        assertEquals(new BigDecimal("300.01"), ScoringService.incomePerMember(List.of(STUDENT, mother)));
    }

    @ParameterizedTest
    @CsvSource({"500.01, 300.00", "500.02, 300.01"})
    void roundsRepeatingQuotientsOnEitherSideOfIncomeThreshold(BigDecimal salary, BigDecimal expected) {
        var mother = new HouseholdMember(2, "Majka", Relation.MAJKA, 1980, MemberStatus.ZAPOSLEN, false,
                List.of(new Income(IncomeType.PLATA, null, salary)));
        var father = new HouseholdMember(3, "Otac", Relation.OTAC, 1978, MemberStatus.ZAPOSLEN, false,
                List.of(new Income(IncomeType.PLATA, null, new BigDecimal("400.00"))));

        assertEquals(expected, ScoringService.incomePerMember(List.of(STUDENT, mother, father)));
    }

    @Test
    void noCriteriaGiveZeroInBothCalculationAndDisplay() {
        assertEquals(0, ScoringService.total(List.of()).signum());
        assertEquals(0, ScoringService.totalOf(List.of()).signum());
    }
}
