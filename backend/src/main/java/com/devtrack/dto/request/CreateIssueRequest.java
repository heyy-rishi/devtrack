package com.devtrack.dto.request;

import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateIssueRequest(
        @NotBlank(message = "Issue title is required")
        @Size(min = 3, max = 200, message = "Title must be between 3 and 200 characters")
        String title,

        @Size(max = 10000, message = "Description must not exceed 10000 characters")
        String description,

        @NotNull(message = "Issue type is required")
        IssueType issueType,

        @NotNull(message = "Issue priority is required")
        IssuePriority priority,

        Long assigneeId,

        LocalDate dueDate
) {
}
