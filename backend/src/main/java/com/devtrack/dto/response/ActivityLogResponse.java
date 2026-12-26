package com.devtrack.dto.response;

import com.devtrack.enums.ActivityType;

import java.time.Instant;

public record ActivityLogResponse(
        Long id,
        Long projectId,
        Long issueId,
        String issueTitle,
        Long actorId,
        String actorName,
        ActivityType activityType,
        String description,
        String detailsJson,
        Instant createdAt
) {
}
