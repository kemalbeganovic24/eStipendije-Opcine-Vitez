package org.example.service;

import org.example.model.Application;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.HouseholdMember.Income;
import org.example.model.HouseholdMember.Relation;
import org.example.model.Konkurs;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.service.ApplicationDraft.Studies;
import org.example.util.DateTimes;
import org.example.model.DraftDocument;
import org.example.model.Kategorija;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class DraftRules {
    private DraftRules() {}

    static boolean open(Konkurs competition, LocalDateTime now) {
        return competition.getStatus() == StatusKonkursa.OTVOREN
                && !now.isBefore(competition.getDatumOd()) && !now.isAfter(competition.getDatumDo());
    }

    static void requireEditable(Application existing, long studentId) {
        if (!Objects.equals(existing.getStudentId(), studentId) || existing.getStatus() != StatusPrijave.DRAFT) {
            throw new IllegalArgumentException("Za vaš JMBG već postoji prijava na ovaj konkurs. "
                    + "Nije moguće podnijeti drugu prijavu.");
        }
    }

    public static BigDecimal decimal(String text, String label) {
        String value = text == null ? "" : text.strip();
        if (value.isEmpty()) {
            return null;
        }
        if (!value.matches("[0-9]{1,10}([.,][0-9]{1,2})?")) {
            throw new IllegalArgumentException(label + " mora biti nenegativan broj s najviše dvije decimale.");
        }
        return new BigDecimal(value.replace(',', '.'));
    }

    public static void validateHousehold(List<HouseholdMember> members) {
        if (members.stream().filter(HouseholdMember::applicant).count() != 1) {
            throw new IllegalArgumentException("Kućna lista mora sadržavati jednog podnosioca prijave.");
        }
        var keys = new HashSet<Long>();
        int year = LocalDate.now(DateTimes.LOCAL_ZONE).getYear();
        for (HouseholdMember member : members) {
            AccountValidation.personName(member.name(), "Ime i prezime člana", 200, true);
            if (!keys.add(member.key()) || member.relation() == null || member.status() == null
                    || member.applicant() != (member.relation() == Relation.STUDENT)) {
                throw new IllegalArgumentException("Provjerite srodstvo i status članova domaćinstva.");
            }
            if (member.birthYear() < 1900 || member.birthYear() > year) {
                throw new IllegalArgumentException("Godina rođenja mora biti između 1900. i " + year + ".");
            }
            if (member.incomes().size() > 1) {
                throw new IllegalArgumentException("Za člana " + member.name() + " ostavite samo jedno primanje.");
            }
            for (Income income : member.incomes()) {
                AccountValidation.optional(income.description(), "Opis primanja", 255);
                BigDecimal amount = income.amount();
                if (income.type() == null || amount == null || amount.signum() < 0 || amount.scale() > 2
                        || amount.compareTo(new BigDecimal("9999999999.99")) > 0) {
                    throw new IllegalArgumentException("Za svako primanje odaberite vrstu i unesite mjesečni iznos.");
                }
            }
        }
    }

    public static Map<Slot, RequiredDocument> applicable(List<RequiredDocument> requirements, long categoryId,
                                                         Studies studies, List<HouseholdMember> members) {
        return applicable(requirements, categoryId, studies, members, LocalDate.now(DateTimes.LOCAL_ZONE).getYear());
    }

    static Map<Slot, RequiredDocument> applicable(List<RequiredDocument> requirements, long categoryId,
                                                  Studies studies, List<HouseholdMember> members, int year) {
        Map<Slot, RequiredDocument> result = new LinkedHashMap<>();
        for (RequiredDocument requirement : requirements) {
            Integer from = requirement.getGodinaOd();
            Integer to = requirement.getGodinaDo();
            if (!requirement.isAktivan()
                    || requirement.getKategorijaId() != null && !Objects.equals(requirement.getKategorijaId(), categoryId)
                    || requirement.getCiklusStudija() != null && requirement.getCiklusStudija() != studies.cycle()
                    || from != null && (studies.year() == null || studies.year() < from)
                    || to != null && (studies.year() == null || studies.year() > to)) {
                continue;
            }
            if (requirement.getOdnosiSeNa() == OdnosiSeNa.STUDENT) {
                result.put(new Slot(requirement.getId(), null), requirement);
            } else {
                // Kućna lista sadrži samo godinu rođenja.
                for (HouseholdMember member : members) {
                    if (requirement.getOdnosiSeNa() == OdnosiSeNa.CLAN_DOMACINSTVA || year - member.birthYear() >= 18) {
                        result.put(new Slot(requirement.getId(), member.key()), requirement);
                    }
                }
            }
        }
        return result;
    }
    /** VES-111: prosjek mora zadovoljiti minimum odabrane kategorije. */
    public static void requireAverage(Kategorija category, BigDecimal average) {
        BigDecimal minimum = category.getMinProsjek();
        if (minimum != null && (average == null || average.compareTo(minimum) < 0)) {
            throw new IllegalArgumentException("Prosjek ocjena je ispod minimuma za kategoriju \""
                    + category.getNaziv() + "\" (" + minimum.stripTrailingZeros().toPlainString().replace('.', ',')
                    + ").");
        }
    }

    /** VES-110: svaki obavezan prilog koji važi za ovu prijavu mora imati PDF. */
    public static List<Slot> missingDocuments(Map<Slot, RequiredDocument> applicable,
                                              Map<Slot, DraftDocument> attached) {
        return applicable.entrySet().stream()
                .filter(entry -> entry.getValue().isObavezan() && !attached.containsKey(entry.getKey().first()))
                .map(Map.Entry::getKey).toList();
    }
}
