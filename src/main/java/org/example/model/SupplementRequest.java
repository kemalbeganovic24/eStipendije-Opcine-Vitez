package org.example.model;

import java.time.LocalDateTime;

/** Podaci o trenutno zatraženoj dopuni, bez lokacije PDF-a ili drugih kandidata. */
public record SupplementRequest(long applicationId, long documentId, String competition, String protocol,
                                String documentType, String fileName, int version,
                                String reason, LocalDateTime deadline, LocalDateTime requestedAt) {}
