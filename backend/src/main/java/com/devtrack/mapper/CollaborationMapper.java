package com.devtrack.mapper;

import com.devtrack.dto.response.ActivityLogResponse;
import com.devtrack.dto.response.CommentResponse;
import com.devtrack.entity.ActivityLog;
import com.devtrack.entity.Comment;

public final class CollaborationMapper {

    private CollaborationMapper() {
    }

    public static CommentResponse toCommentResponse(Comment comment) {
        return new CommentResponse(
                comment.getId(),
                comment.getIssue().getId(),
                comment.getAuthor().getId(),
                comment.getAuthor().getName(),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.getUpdatedAt()
        );
    }

    public static ActivityLogResponse toActivityResponse(ActivityLog log) {
        return new ActivityLogResponse(
                log.getId(),
                log.getProject().getId(),
                log.getIssue() != null ? log.getIssue().getId() : null,
                log.getIssue() != null ? log.getIssue().getTitle() : null,
                log.getActor().getId(),
                log.getActor().getName(),
                log.getActivityType(),
                log.getDescription(),
                log.getDetailsJson(),
                log.getCreatedAt()
        );
    }
}
