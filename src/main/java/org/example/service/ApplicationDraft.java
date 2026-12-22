package org.example.service;

import org.example.model.Application;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.Kategorija;
import org.example.model.RequiredDocument;
import org.example.model.Student;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record ApplicationDraft(Student student, Application application, List<Kategorija> categories,
                               List<HouseholdMember> members, List<RequiredDocument> requirements,
                               Map<Integer, String> documentTypes, Map<Slot, DraftDocument> documents) {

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
            return new Contact(AccountValidation.optional(parent, "Ime roditelja", 100),
                    AccountValidation.required(address, "Adresa", 255),
                    AccountValidation.required(town, "Mjesto", 120),
                    AccountValidation.required(municipality, "Općina", 120),
                    AccountValidation.optional(phone, "Telefon", 30));
        }
    }

    public record Studies(String university, String faculty, String program, CiklusStudija cycle,
                          Integer year, BigDecimal average) {
        public Studies validated(boolean complete) {
            if (year != null && (year < 1 || year > 8)) {
                throw new IllegalArgumentException("Godina studija mora biti između 1 i 8.");
            }
            StudentValidation.average(average);
            if (complete && (cycle == null || year == null || average == null)) {
                throw new IllegalArgumentException("Odaberite ciklus i godinu studija te unesite prosjek ocjena.");
            }
            return new Studies(AccountValidation.optional(university, "Univerzitet", 255),
                    complete ? AccountValidation.required(faculty, "Fakultet", 255)
                            : AccountValidation.optional(faculty, "Fakultet", 255),
                    AccountValidation.optional(program, "Smjer", 255), cycle, year, average);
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
