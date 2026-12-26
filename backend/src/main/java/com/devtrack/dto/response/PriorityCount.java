package com.devtrack.dto.response;

import com.devtrack.enums.IssuePriority;

/**
 * Typed JPQL constructor projection for {@code GROUP BY i.priority} aggregations.
 */
public record PriorityCount(
        IssuePriority priority,
        long count
) {
}
