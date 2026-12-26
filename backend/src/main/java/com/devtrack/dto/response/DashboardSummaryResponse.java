package com.devtrack.dto.response;

import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;

import java.util.List;
import java.util.Map;

/**
 * Aggregated analytics payload computed strictly on the backend via JPQL {@code GROUP BY}.
 */
public record DashboardSummaryResponse(
        long totalProjects,
        long totalIssues,
        long openIssues,
        long inProgressIssues,
        long resolvedIssues,
        long assignedToMeCount,
        Map<IssuePriority, Long> issuesByPriority,
        Map<IssueStatus, Long> issuesByStatus,
        List<IssueResponse> assignedToMe,
        List<ActivityLogResponse> recentActivity
) {
}
