package org.example.model;

/** Jedan prilog po zahtjevu i osobi. Za dokument studenta ključ člana je null. */
public record DraftDocument(Slot slot, String name, int version) {
    public record Slot(long requirementId, Long memberKey) {}
}
