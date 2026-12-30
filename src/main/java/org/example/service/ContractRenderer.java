package org.example.service;

import org.example.dao.ContractViewDao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Popunjavanje šablona ugovora imenovanim placeholderima oblika {{naziv}}. */
public final class ContractRenderer {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-z_]+)\\s*}}");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy.");

    public static final Set<String> PLACEHOLDERS = Set.of("broj_ugovora", "datum_ugovora", "student_ime_prezime", "student_ime", "student_prezime",
            "student_adresa", "student_mjesto", "broj_racuna", "naziv_banke", "kategorija", "konkurs",
            "akademska_godina", "mjesecni_iznos", "broj_rata", "ukupni_iznos", "protokol_prijave");

    private ContractRenderer() {}

    /** Prijavljuje placeholdere koji ne postoje, da se greška u šablonu vidi pri spremanju, a ne u PDF-u. */
    public static Set<String> unknownPlaceholders(String template) {
        Set<String> unknown = new LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(template == null ? "" : template);
        while (matcher.find()) {
            if (!PLACEHOLDERS.contains(matcher.group(1))) unknown.add("{{" + matcher.group(1) + "}}");
        }
        return unknown;
    }

    public static Map<String, String> values(ContractViewDao.RenderData data) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("broj_ugovora", data.number());
        values.put("datum_ugovora", date(data.contractDate()));
        values.put("student_ime_prezime", data.firstName() + " " + data.lastName());
        values.put("student_ime", data.firstName());
        values.put("student_prezime", data.lastName());
        values.put("student_adresa", data.address());
        values.put("student_mjesto", data.place());
        values.put("broj_racuna", data.account());
        values.put("naziv_banke", data.bank());
        values.put("kategorija", data.category());
        values.put("konkurs", data.competition());
        values.put("akademska_godina", data.academicYear());
        values.put("mjesecni_iznos", money(data.monthly()));
        values.put("broj_rata", Integer.toString(data.installments()));
        values.put("ukupni_iznos", money(data.total()));
        values.put("protokol_prijave", data.protocol() == null ? "" : data.protocol());
        return values;
    }

    public static String render(String template, Map<String, String> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = values.getOrDefault(matcher.group(1), matcher.group());
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String date(LocalDate date) {
        return date == null ? "" : date.format(DATE);
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "" : amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',')
                + " KM";
    }

}