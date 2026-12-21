package org.example.model;

/** Najnovija verzija pojedinog priloga. Putanja je relativna u odnosu na spremište. */
public record DraftDocument(Slot slot, String name, int version, long sizeBytes, String storageKey,
                            String sha256, Integrity integrity) {
    public enum Integrity { UNCHECKED, VERIFIED, UNAVAILABLE, MISMATCH }

    public DraftDocument checked(Integrity result) {
        return new DraftDocument(slot, name, version, sizeBytes, storageKey, sha256, result);
    }

    /** Svaki PDF za isti zahtjev i osobu ima zaseban redni broj i niz verzija. */
    public record Slot(long requirementId, Long memberKey, int number) {
        public Slot(long requirementId, Long memberKey) {
            this(requirementId, memberKey, 1);
        }

        public Slot {
            if (number < 1 || number > 65535) {
                throw new IllegalArgumentException("Neispravan redni broj priloga.");
            }
        }

        public Slot first() {
            return new Slot(requirementId, memberKey);
        }
    }
}
