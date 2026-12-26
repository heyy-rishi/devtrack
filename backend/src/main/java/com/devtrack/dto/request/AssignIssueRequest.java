package com.devtrack.dto.request;

/**
 * Assigns an issue to a project member, or unassigns it when {@code assigneeId} is {@code null}.
 */
public record AssignIssueRequest(
        Long assigneeId,
        Long version
) {
}
