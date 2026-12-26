package com.devtrack.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Payload for creating a new software project.
 * {@code projectKey} follows Jira-style uppercase identifiers (e.g. {@code DEV}, {@code CORE2}).
 */
public record CreateProjectRequest(
        @NotBlank(message = "Project name is required")
        @Size(min = 2, max = 120, message = "Project name must be between 2 and 120 characters")
        String name,

        @NotBlank(message = "Project key is required")
        @Size(min = 2, max = 16, message = "Project key must be between 2 and 16 characters")
        @Pattern(
                regexp = "^[A-Za-z][A-Za-z0-9_]*$",
                message = "Project key must start with a letter and contain only letters, numbers, or underscores"
        )
        String projectKey,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description
) {
}
