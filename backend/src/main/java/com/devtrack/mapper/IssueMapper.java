package com.devtrack.mapper;

import com.devtrack.dto.response.IssueResponse;
import com.devtrack.entity.Issue;

public final class IssueMapper {

    private IssueMapper() {
    }

    public static IssueResponse toResponse(Issue issue) {
        return new IssueResponse(
                issue.getId(),
                issue.getProject().getId(),
                issue.getProject().getProjectKey(),
                issue.getTitle(),
                issue.getDescription(),
                issue.getIssueType(),
                issue.getPriority(),
                issue.getStatus(),
                issue.getReporter().getId(),
                issue.getReporter().getName(),
                issue.getAssignee() != null ? issue.getAssignee().getId() : null,
                issue.getAssignee() != null ? issue.getAssignee().getName() : null,
                issue.getDueDate(),
                issue.getVersion(),
                issue.getCreatedAt(),
                issue.getUpdatedAt()
        );
    }
}
