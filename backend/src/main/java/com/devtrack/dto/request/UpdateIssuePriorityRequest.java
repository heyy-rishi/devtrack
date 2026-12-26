package com.devtrack.dto.request;

import com.devtrack.enums.IssuePriority;
import jakarta.validation.constraints.NotNull;

public record UpdateIssuePriorityRequest(
        @NotNull(message = "Priority is required")
        IssuePriority priority,
        Long version
) {
}
