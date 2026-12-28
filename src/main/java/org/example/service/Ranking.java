package org.example.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** VES-59: redoslijed prijava po bodovima; izjednačenje po pravilima iz baze (pravila_izjednacenja). */
public final class Ranking {
    private Ranking() {}

    /** Nazivi odgovaraju vrijednostima ENUM-a pravila_izjednacenja.pravilo. */
    public enum TieBreaker {
        VISI_PROSJEK, NIZI_PRIHOD_PO_CLANU, VISA_GODINA_STUDIJA, RANIJE_VRIJEME_PRIJAVE
    }

    public record Candidate(long applicationId, BigDecimal total, BigDecimal average, BigDecimal incomePerMember,
                            Integer studyYear, LocalDateTime received, String firstName, String lastName) {}

    /** appliedTieBreaker je pravilo koje je razdvojilo ovu prijavu od prethodne; null ako nije bilo izjednačenja. */
    public record Entry(int position, Candidate candidate, TieBreaker appliedTieBreaker) {}

    /** Ako baza nema pravila, koristi se ovaj redoslijed. */
    public static final List<TieBreaker> DEFAULT_RULES = List.of(TieBreaker.values());

    public static List<Entry> rank(List<Candidate> candidates, List<TieBreaker> rules) {
        List<TieBreaker> order = rules == null || rules.isEmpty() ? DEFAULT_RULES : rules;
        Comparator<Candidate> byTotal = Comparator.comparing(Candidate::total).reversed();
        Comparator<Candidate> full = byTotal;
        for (TieBreaker rule : order) {
            full = full.thenComparing(comparator(rule));
        }
        // Posljednji kriterij za stabilan, ponovljiv redoslijed.
        full = full.thenComparingLong(Candidate::applicationId);
        List<Candidate> sorted = new ArrayList<>(candidates);
        sorted.sort(full);
        List<Entry> result = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            Candidate current = sorted.get(i);
            TieBreaker applied = null;
            if (i > 0) {
                Candidate previous = sorted.get(i - 1);
                if (previous.total().compareTo(current.total()) == 0) {
                    for (TieBreaker rule : order) {
                        if (comparator(rule).compare(previous, current) != 0) {
                            applied = rule;
                            break;
                        }
                    }
                }
            }
            result.add(new Entry(i + 1, current, applied));
        }
        return result;
    }

    private static Comparator<Candidate> comparator(TieBreaker rule) {
        return switch (rule) {
            case VISI_PROSJEK -> Comparator.comparing(Candidate::average,
                    Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()));
            case NIZI_PRIHOD_PO_CLANU -> Comparator.comparing(Candidate::incomePerMember,
                    Comparator.nullsLast(Comparator.<BigDecimal>naturalOrder()));
            case VISA_GODINA_STUDIJA -> Comparator.comparing(Candidate::studyYear,
                    Comparator.nullsLast(Comparator.<Integer>reverseOrder()));
            case RANIJE_VRIJEME_PRIJAVE -> Comparator.comparing(Candidate::received,
                    Comparator.nullsLast(Comparator.<LocalDateTime>naturalOrder()));
        };
    }
}
