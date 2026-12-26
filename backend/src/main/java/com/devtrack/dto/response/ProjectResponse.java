package com.devtrack.dto.response;

import com.devtrack.enums.ProjectRole;
import com.devtrack.enums.ProjectStatus;

import java.time.Instant;

public record ProjectResponse(
        Long id,
        String name,
        String projectKey,
        String description,
        Long ownerId,
        String ownerName,
        ProjectStatus status,
        ProjectRole myRole,
        Instant createdAt,
        Instant updatedAt
) {
}
