package org.example.controller;

import org.example.model.Konkurs;
import org.example.model.StatusKonkursa;

import java.util.Locale;
import java.util.function.Predicate;

/** Prazna pretraga i neodabrani filteri ne ograničavaju listu konkursa. */
record KonkursFilter(String query, StatusKonkursa status, String year) implements Predicate<Konkurs> {

    KonkursFilter {
        query = normalize(query);
    }

    @Override
    public boolean test(Konkurs competition) {
        return (status == null || status == competition.getStatus())
                && (year == null || year.equals(competition.getAkademskaGodina()))
                && (query.isEmpty() || normalize(competition.getNaziv()).contains(query)
                    || normalize(competition.getAkademskaGodina()).contains(query));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT)
                .replace('č', 'c').replace('ć', 'c').replace('đ', 'd')
                .replace('š', 's').replace('ž', 'z');
    }
}
