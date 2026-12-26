package com.devtrack.dto.response;

import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;

import java.time.Instant;
import java.time.LocalDate;

public record IssueResponse(
        Long id,
        Long projectId,
        String projectKey,
        String title,
        String description,
        IssueType issueType,
        IssuePriority priority,
        IssueStatus status,
        Long reporterId,
        String reporterName,
        Long assigneeId,
        String assigneeName,
        LocalDate dueDate,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
