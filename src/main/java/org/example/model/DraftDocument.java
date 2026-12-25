package org.example.model;

import java.time.LocalDateTime;
import java.util.List;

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
}
