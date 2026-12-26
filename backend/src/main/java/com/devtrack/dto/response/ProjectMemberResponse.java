package com.devtrack.dto.response;

import com.devtrack.enums.ProjectRole;

import java.time.Instant;

public record ProjectMemberResponse(
        Long id,
        Long userId,
        String name,
        String email,
        ProjectRole role,
        Instant joinedAt
) {
}
