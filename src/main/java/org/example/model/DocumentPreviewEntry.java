package org.example.model;

import java.time.LocalDateTime;

/** Metapodaci za tabelu priloga, bez ključa spremišta ili pristupnih podataka. */
public record DocumentPreviewEntry(long id, String type, String name, long sizeBytes,
                                   int version, LocalDateTime uploadedAt,
                                   StatusDokumenta status, String note, boolean latest,
                                   Long reviewedBy, LocalDateTime reviewedAt, DraftDocument.Slot slot) {}
