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
    public enum IncomeType {
        PLATA("PLATNA_LISTA", "Platna lista"),
        PENZIJA("PENZIONI_CEK", "Penzioni ček"),
        SOCIJALNA_POMOC("SOCIJALNA_POMOC", "Potvrda o socijalnoj pomoći"),
        HONORAR("HONORAR", "Potvrda o honoraru"),
        OSTALO("OSTALO_PRIMANJE", "Dokaz o ostalim primanjima");

        private final TipDokumenta proof;

        IncomeType(String code, String title) {
            proof = new TipDokumenta(0, code, title);
        }

        public TipDokumenta proof() { return proof; }
    }

    public record Income(IncomeType type, String description, BigDecimal amount) {}
}
