package org.example.service;

/** Zadani primjer šablona. Pravni tekst treba da pregleda Općina prije stvarne upotrebe. */
public final class ContractTemplates {
    public static final String DEFAULT_NAME = "Ugovor o stipendiranju";

    public static final String DEFAULT_TEXT = """
            UGOVOR O STIPENDIRANJU br. {{broj_ugovora}}

            Zaključen dana {{datum_ugovora}} između:

            1. Općine Vitez (u daljem tekstu: Davalac stipendije), i
            2. {{student_ime_prezime}}, {{student_adresa}}, {{student_mjesto}} (u daljem tekstu: Stipendista).

            Član 1.
            Ugovor se zaključuje na osnovu javnog konkursa "{{konkurs}}" za akademsku {{akademska_godina}} godinu, kategorija "{{kategorija}}", prijava broj {{protokol_prijave}}.

            Član 2.
            Davalac stipendije se obavezuje da Stipendisti isplaćuje stipendiju u mjesečnom iznosu od {{mjesecni_iznos}}, u {{broj_rata}} mjesečnih rata, što ukupno iznosi {{ukupni_iznos}}.

            Član 3.
            Isplata se vrši na račun Stipendiste broj {{broj_racuna}}, otvoren kod banke {{naziv_banke}}.

            Član 4.
            Stipendista se obavezuje da redovno studira i da Davaocu stipendije dostavi dokaz o upisu i položenim ispitima kada se to od njega zatraži.

            Član 5.
            Ugovor se sačinjava u dva istovjetna primjerka, od kojih svaka strana zadržava po jedan.

            Za Davaoca stipendije                                   Stipendista

            ______________________                                 ______________________
            """;

    private ContractTemplates() {}
}
