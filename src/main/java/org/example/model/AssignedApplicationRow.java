package org.example.model;

import java.time.LocalDateTime;

/** Minimal read-only projection for the committee's own assignment list. */
public record AssignedApplicationRow(long applicationId, String protocol, long studentId,
                                     long competitionId, String competitionName, String academicYear,
                                     StatusPrijave applicationStatus, StatusDodjele assignmentStatus,
                                     LocalDateTime submittedAt, LocalDateTime assignedAt) {
    public String competitionLabel() {
        return competitionName + " (" + academicYear + ")";
    }
}
