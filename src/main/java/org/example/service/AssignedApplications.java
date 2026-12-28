package org.example.service;

import org.example.model.AssignedApplicationRow;
import org.example.model.StatusDodjele;
import org.example.model.StatusPrijave;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** One consistent, already authorized snapshot; filters never widen its scope. */
public record AssignedApplications(List<AssignedApplicationRow> rows) {
    public AssignedApplications {
        rows = List.copyOf(rows);
    }

    public record Competition(long id, String label) {}

    public List<Competition> competitions() {
        Map<Long, Competition> distinct = new TreeMap<>();
        for (var row : rows) {
            distinct.putIfAbsent(row.competitionId(),
                    new Competition(row.competitionId(), row.competitionLabel()));
        }
        return distinct.values().stream()
                .sorted(Comparator.comparing(Competition::label, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingLong(Competition::id))
                .toList();
    }

    public List<AssignedApplicationRow> filter(Long competitionId, StatusPrijave applicationStatus,
                                               StatusDodjele assignmentStatus, String search) {
        String value = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
        return rows.stream()
                .filter(row -> competitionId == null || row.competitionId() == competitionId)
                .filter(row -> applicationStatus == null || row.applicationStatus() == applicationStatus)
                .filter(row -> assignmentStatus == null || row.assignmentStatus() == assignmentStatus)
                .filter(row -> value.isEmpty()
                        || (row.protocol() != null && row.protocol().toLowerCase(Locale.ROOT).contains(value))
                        || Long.toString(row.studentId()).equals(value))
                .toList();
    }
}
