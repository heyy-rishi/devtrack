package com.devtrack.dto.request;

import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Partial update payload for issue details.
 * Passing {@code version} enables optimistic concurrency checks across HTTP requests.
 */
public record UpdateIssueRequest(
        @Size(min = 3, max = 200, message = "Title must be between 3 and 200 characters")
        String title,

        @Size(max = 10000, message = "Description must not exceed 10000 characters")
        String description,

        IssueType issueType,
        IssuePriority priority,
        IssueStatus status,
        LocalDate dueDate,
        Long version
) {
}
