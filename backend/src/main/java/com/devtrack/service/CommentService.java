package com.devtrack.service;

import com.devtrack.dto.request.CreateCommentRequest;
import com.devtrack.dto.request.UpdateCommentRequest;
import com.devtrack.dto.response.CommentResponse;
import com.devtrack.entity.Comment;
import com.devtrack.entity.Issue;
import com.devtrack.entity.Project;
import com.devtrack.entity.User;
import com.devtrack.enums.ActivityType;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.ProjectRole;
import com.devtrack.exception.ForbiddenException;
import com.devtrack.exception.ResourceNotFoundException;
import com.devtrack.mapper.CollaborationMapper;
import com.devtrack.repository.CommentRepository;
import com.devtrack.repository.IssueRepository;
import com.devtrack.repository.UserRepository;
import com.devtrack.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Manages issue comments and records matching audit entries inside the same transaction.
 */
@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final IssueRepository issueRepository;
    private final UserRepository userRepository;
    private final ProjectAuthorizationService authService;
    private final ActivityLogService activityLogService;

    public CommentService(
            CommentRepository commentRepository,
            IssueRepository issueRepository,
            UserRepository userRepository,
            ProjectAuthorizationService authService,
            ActivityLogService activityLogService
    ) {
        this.commentRepository = commentRepository;
        this.issueRepository = issueRepository;
        this.userRepository = userRepository;
        this.authService = authService;
        this.activityLogService = activityLogService;
    }

    @Transactional
    public CommentResponse addComment(
            Long projectId,
            Long issueId,
            CreateCommentRequest request,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        authService.requireAnyRole(projectId, principal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        User author = findUser(principal.getId());

        Comment saved = commentRepository.saveAndFlush(new Comment(issue, author, request.content().trim()));
        activityLogService.record(
                project,
                issue,
                author,
                ActivityType.COMMENT_ADDED,
                "Added a comment on '" + issue.getTitle() + "'",
                Map.of("commentId", saved.getId())
        );

        return CollaborationMapper.toCommentResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> listComments(Long projectId, Long issueId, UserPrincipal principal) {
        authService.requireProject(projectId);
        authService.requireMember(projectId, principal);
        findScopedIssue(projectId, issueId);

        return commentRepository.findByIssueIdOrderByCreatedAtAsc(issueId).stream()
                .map(CollaborationMapper::toCommentResponse)
                .toList();
    }

    @Transactional
    public CommentResponse updateComment(
            Long projectId,
            Long issueId,
            Long commentId,
            UpdateCommentRequest request,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        authService.requireAnyRole(projectId, principal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        Comment comment = findScopedComment(issueId, commentId);

        // Only the original author may edit their own comment text.
        if (!comment.getAuthor().getId().equals(principal.getId())) {
            throw new ForbiddenException("You can only edit your own comments");
        }

        comment.setContent(request.content().trim());
        Comment saved = commentRepository.saveAndFlush(comment);

        User actor = findUser(principal.getId());
        activityLogService.record(
                project,
                issue,
                actor,
                ActivityType.COMMENT_UPDATED,
                "Updated a comment on '" + issue.getTitle() + "'",
                Map.of("commentId", saved.getId())
        );

        return CollaborationMapper.toCommentResponse(saved);
    }

    @Transactional
    public void deleteComment(
            Long projectId,
            Long issueId,
            Long commentId,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        ProjectRole role = authService.requireAnyRole(
                projectId, principal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        Comment comment = findScopedComment(issueId, commentId);

        boolean isAuthor = comment.getAuthor().getId().equals(principal.getId());
        boolean isManagerOrAdmin = role == ProjectRole.PROJECT_MANAGER
                || principal.getGlobalRole() == GlobalRole.ADMIN;
        if (!isAuthor && !isManagerOrAdmin) {
            throw new ForbiddenException("You can only delete your own comments");
        }

        Long deletedId = comment.getId();
        commentRepository.delete(comment);

        User actor = findUser(principal.getId());
        activityLogService.record(
                project,
                issue,
                actor,
                ActivityType.COMMENT_DELETED,
                "Deleted a comment on '" + issue.getTitle() + "'",
                Map.of("commentId", deletedId)
        );
    }

    private Issue findScopedIssue(Long projectId, Long issueId) {
        return issueRepository.findByIdAndProjectId(issueId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Issue " + issueId + " not found in project " + projectId));
    }

    private Comment findScopedComment(Long issueId, Long commentId) {
        return commentRepository.findByIdAndIssueId(commentId, issueId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Comment " + commentId + " not found on issue " + issueId));
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
