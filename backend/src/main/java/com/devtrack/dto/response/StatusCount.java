package com.devtrack.dto.response;

import com.devtrack.enums.IssueStatus;

/**
 * Typed JPQL constructor projection for {@code GROUP BY i.status} aggregations.
 */
public record StatusCount(
        IssueStatus status,
        long count
) {
}
