package org.example.service;

import org.example.model.Application;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.Kategorija;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.Student;
import org.example.model.TipDokumenta;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record ApplicationDraft(Student student, Application application, List<Kategorija> categories,
                               List<HouseholdMember> members, List<RequiredDocument> requirements,
                               Map<Integer, TipDokumenta> documentTypes, Map<Slot, DraftDocument> documents) {

    /** Isti spisak za prikaz i provjeru priloga pri spremanju nacrta. */
    public Map<Slot, RequiredDocument> applicable(long categoryId, Studies studies, List<HouseholdMember> household) {
        var submitted = application == null ? null : org.example.util.DateTimes.toLocalDate(application.getVrijemeZaprimanja());
        var slots = submitted == null ? DraftRules.applicable(requirements, categoryId, studies, household)
                : DraftRules.applicable(requirements, categoryId, studies, household, submitted.getYear());
        for (var member : household) {
            if (member.incomes().isEmpty()) continue;
            var income = member.incomes().getFirst().type();
            boolean configured = slots.entrySet().stream().anyMatch(entry -> {
                if (!Objects.equals(entry.getKey().memberKey(), member.key())) return false;
                var type = documentTypes.get(entry.getValue().getTipDokumentaId());
                return type != null && ("DOKAZ_PRIMANJA".equals(type.sifra()) || income.proof().sifra().equals(type.sifra()));
            });
            if (!configured) {
                var proof = new RequiredDocument(application.getKonkursId(), categoryId, 0, true, null,
                        null, null, null, OdnosiSeNa.CLAN_DOMACINSTVA, null, true);
                proof.setId(0L);
                slots.put(new Slot(0, member.key(), 1, income), proof);
            }
        }
        return slots;
    }

    public TipDokumenta typeFor(Slot slot, RequiredDocument requirement) {
        return slot.incomeType() == null ? documentTypes.get(requirement.getTipDokumentaId()) : slot.incomeType().proof();
    }

    public static List<String> studyingSiblings(List<HouseholdMember> household) {
        return household.stream().filter(m -> m.relation() == HouseholdMember.Relation.BRAT
                        || m.relation() == HouseholdMember.Relation.SESTRA)
                .filter(m -> m.status() == HouseholdMember.MemberStatus.STUDENT_UCENIK)
                .map(HouseholdMember::name).toList();
    }

    public record Obligation(boolean required, boolean schoolProof, boolean incomeProof) {}

    public Obligation obligation(Slot slot, RequiredDocument requirement, HouseholdMember member, List<String> siblings) {
        var type = typeFor(slot, requirement);
        String code = type == null ? "" : type.sifra();
        boolean income = slot.incomeType() != null || member != null && !member.incomes().isEmpty()
                && ("DOKAZ_PRIMANJA".equals(code) || member.incomes().getFirst().type().proof().sifra().equals(code));
        boolean school = requirement.isUslovan() && "POTVRDA_SKOL".equals(code) && !siblings.isEmpty() && member == null;
        return new Obligation(requirement.isObavezan() || school || income, school, income);
    }

    int nextDocumentVersion(Slot slot) {
        DraftDocument previous = documents.get(slot);
        if (previous == null) {
            return 1;
        }
        // dokumenti_prijave.verzija je SMALLINT UNSIGNED.
        if (previous.version() >= 65535) {
            throw new IllegalArgumentException("Dostignut je najveći broj verzija ovog priloga.");
        }
        return previous.version() + 1;
    }

    public record Contact(String parent, String address, String town, String municipality, String phone) {
        public static Contact from(Student student) {
            return new Contact(student.getImeRoditelja(), student.getAdresa(), student.getMjesto(),
                    student.getOpcina(), student.getTelefon());
        }

        public Contact validated() {
            return new Contact(AccountValidation.personName(parent, "Ime roditelja", 100, true),
                    AccountValidation.textWithLetters(address, "Adresa", 255, true),
                    AccountValidation.textWithLetters(town, "Mjesto", 120, true),
                    AccountValidation.textWithLetters(municipality, "Općina", 120, true),
                    AccountValidation.phone(phone, true));
        }
    }

    public record Studies(String university, String faculty, String program, CiklusStudija cycle,
                          Integer year, BigDecimal average) {
        public static final int MAX_YEAR = 6;

        void applyTo(Application app) {
            app.setUniverzitetSnapshot(university);
            app.setFakultetSnapshot(faculty);
            app.setSmjerSnapshot(program);
            app.setCiklusStudijaSnapshot(cycle);
            app.setGodinaStudijaSnapshot(year);
            app.setProsjekOcjenaSnapshot(average);
        }

        public Studies validated() {
            String universityName = AccountValidation.textWithLetters(university, "Univerzitet", 255, true);
            String facultyName = AccountValidation.textWithLetters(faculty, "Fakultet", 255, true);
            String studyProgram = AccountValidation.textWithLetters(program, "Smjer", 255, true);
            if (cycle == null) throw new IllegalArgumentException("Odaberite ciklus studija.");
            if (year == null || year < 1 || year > MAX_YEAR) {
                throw new IllegalArgumentException("Odaberite godinu studija od 1 do " + MAX_YEAR + ".");
            }
            if (average == null) throw new IllegalArgumentException("Unesite prosjek ocjena.");
            StudentValidation.average(average);
            return new Studies(universityName, facultyName, studyProgram, cycle, year, average);
        }
    }

    public record Changes(long competitionId, long categoryId, Long draftId, LocalDateTime draftVersion,
                          LocalDateTime profileVersion, Contact contact, Studies studies, List<HouseholdMember> members,
                          Map<Slot, Path> uploads, Set<Slot> removals) {
        public Changes {
            members = List.copyOf(members);
            uploads = Map.copyOf(uploads);
            removals = Set.copyOf(removals);
        }
    }
}
