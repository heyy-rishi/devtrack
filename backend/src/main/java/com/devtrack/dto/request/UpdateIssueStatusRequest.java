package com.devtrack.dto.request;

import com.devtrack.enums.IssueStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateIssueStatusRequest(
        @NotNull(message = "Status is required")
        IssueStatus status,
        Long version
) {
}
