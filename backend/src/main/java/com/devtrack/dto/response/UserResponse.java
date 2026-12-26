package com.devtrack.dto.response;

import com.devtrack.enums.GlobalRole;

import java.time.Instant;

/**
 * Public representation of a user account. Deliberately omits {@code passwordHash} and {@code tokenVersion}.
 */
public record UserResponse(
        Long id,
        String name,
        String email,
        GlobalRole globalRole,
        String bio,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
