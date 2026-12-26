package com.devtrack.dto.response;

import java.time.Instant;

/**
 * Response payload for {@code GET /api/v1/health}.
 */
public record HealthResponse(
        String status,
        String service,
        String database,
        Instant timestamp
) {
}
