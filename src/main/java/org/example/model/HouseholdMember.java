package org.example.model;

import java.math.BigDecimal;
import java.util.List;

/** Pozitivan ključ je ID iz baze, privremeni ključ vrijedi samo u otvorenom nacrtu. */
public record HouseholdMember(long key, String name, Relation relation, int birthYear,
                              MemberStatus status, boolean applicant, List<Income> incomes) {
    public HouseholdMember {
        incomes = List.copyOf(incomes);
    }

    public enum Relation { STUDENT, OTAC, MAJKA, BRAT, SESTRA, SUPRUZNIK, DIJETE, DJED_NANA, DRUGO }
    public enum MemberStatus { ZAPOSLEN, PENZIONER, NEZAPOSLEN, STUDENT_UCENIK, DIJETE, OSTALO }
    public enum IncomeType { PLATA, PENZIJA, SOCIJALNA_POMOC, HONORAR, OSTALO }

    public record Income(IncomeType type, String description, BigDecimal amount) {}
}
