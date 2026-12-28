package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Aktivni PDF i podaci o ranijim verzijama istog priloga, od novije prema starijoj. */
public record DraftDocument(Slot slot, String name, int version, long sizeBytes, String storageKey,
                            String sha256, Integrity integrity, List<PreviousVersion> history) {
    public enum Integrity { UNCHECKED, VERIFIED, UNAVAILABLE, MISMATCH }

    public record PreviousVersion(int version, String name, long sizeBytes, LocalDateTime createdAt) {}

    public DraftDocument {
        history = List.copyOf(history);
    }

    public DraftDocument(Slot slot, String name, int version, long sizeBytes, String storageKey,
                         String sha256, Integrity integrity) {
        this(slot, name, version, sizeBytes, storageKey, sha256, integrity, List.of());
    }

    public DraftDocument checked(Integrity result) {
        return new DraftDocument(slot, name, version, sizeBytes, storageKey, sha256, result, history);
    }

    /** Svaki PDF za isti zahtjev i osobu ima zaseban redni broj i niz verzija. */
    public record Slot(long requirementId, Long memberKey, int number, HouseholdMember.IncomeType incomeType) {
        public Slot(long requirementId, Long memberKey, int number) {
            this(requirementId, memberKey, number, null);
        }

        public Slot(long requirementId, Long memberKey) {
            this(requirementId, memberKey, 1);
        }

        public Slot {
            if (incomeType != null && (requirementId != 0 || memberKey == null)) {
                throw new IllegalArgumentException("Dokaz primanja mora pripadati članu domaćinstva.");
            }
            if (number < 1 || number > 65535) {
                throw new IllegalArgumentException("Neispravan redni broj priloga.");
            }
        }

        public Slot first() {
            return new Slot(requirementId, memberKey, 1, incomeType);
        }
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
