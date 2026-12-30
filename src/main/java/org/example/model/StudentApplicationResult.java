package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Status prijave i, nakon objave, njen rezultat na važećoj listi kategorije. */
public record StudentApplicationResult(String competition, String academicYear, String category,
                                       String protocol, LocalDateTime receivedAt, StatusPrijave status,
                                       PublishedList list) {
    public record PublishedList(boolean finalList, int version, LocalDateTime publishedAt,
                                Integer position, BigDecimal total, String scholarshipStatus) {}
}
