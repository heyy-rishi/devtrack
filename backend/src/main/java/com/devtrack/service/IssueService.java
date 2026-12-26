package com.devtrack.service;

import com.devtrack.dto.request.AssignIssueRequest;
import com.devtrack.dto.request.CreateIssueRequest;
import com.devtrack.dto.request.UpdateIssuePriorityRequest;
import com.devtrack.dto.request.UpdateIssueRequest;
import com.devtrack.dto.request.UpdateIssueStatusRequest;
import com.devtrack.dto.response.IssueResponse;
import com.devtrack.entity.Issue;
import com.devtrack.entity.Project;
import com.devtrack.entity.User;
import com.devtrack.enums.ActivityType;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
import com.devtrack.enums.ProjectRole;
import com.devtrack.exception.BadRequestException;
import com.devtrack.exception.ForbiddenException;
import com.devtrack.exception.ResourceNotFoundException;
import com.devtrack.mapper.IssueMapper;
import com.devtrack.repository.ActivityLogRepository;
import com.devtrack.repository.CommentRepository;
import com.devtrack.repository.IssueRepository;
import com.devtrack.repository.IssueSpecifications;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.UserRepository;
import com.devtrack.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Core issue management service enforcing project-level RBAC, member-only assignment,
 * optimistic locking checks, safe sorting/pagination, IDOR-scoped lookups, and audit logging.
 */
@Service
public class IssueService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "title", "priority", "status", "dueDate", "createdAt", "updatedAt"
    );

    private final IssueRepository issueRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final CommentRepository commentRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ProjectAuthorizationService authService;
    private final ActivityLogService activityLogService;

    public IssueService(
            IssueRepository issueRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            CommentRepository commentRepository,
            ActivityLogRepository activityLogRepository,
            ProjectAuthorizationService authService,
            ActivityLogService activityLogService
    ) {
        this.issueRepository = issueRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.commentRepository = commentRepository;
        this.activityLogRepository = activityLogRepository;
        this.authService = authService;
        this.activityLogService = activityLogService;
    }

    @Transactional
    public IssueResponse createIssue(Long projectId, CreateIssueRequest request, UserPrincipal principal) {
        Project project = authService.requireProject(projectId);
        ProjectRole role = authService.requireAnyRole(
                projectId, principal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
        authService.requireActive(project);

        User reporter = findUser(principal.getId());

        Issue issue = new Issue(
                project,
                request.title().trim(),
                trimOrNull(request.description()),
                request.issueType(),
                request.priority(),
                reporter
        );
        issue.setDueDate(request.dueDate());

        if (request.assigneeId() != null) {
            if (!isManagerOrAdmin(role, principal)) {
                throw new ForbiddenException("Only a PROJECT_MANAGER can assign issues");
            }
            issue.setAssignee(resolveProjectMemberUser(projectId, request.assigneeId()));
        }

        Issue saved = issueRepository.saveAndFlush(issue);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("issueType", saved.getIssueType().name());
        details.put("priority", saved.getPriority().name());
        if (saved.getAssignee() != null) {
            details.put("assigneeId", saved.getAssignee().getId());
        }
        activityLogService.record(
                project,
                saved,
                reporter,
                ActivityType.ISSUE_CREATED,
                "Created issue '" + saved.getTitle() + "'",
                details
        );

        return IssueMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<IssueResponse> listIssues(
            Long projectId,
            IssueStatus status,
            IssuePriority priority,
            IssueType issueType,
            Long assigneeId,
            String search,
            Pageable pageable,
            UserPrincipal principal
    ) {
        authService.requireProject(projectId);
        authService.requireMember(projectId, principal);

        Pageable safePageable = sanitizePageable(pageable);
        Specification<Issue> spec = IssueSpecifications.build(
                projectId, status, priority, issueType, assigneeId, search);

        return issueRepository.findAll(spec, safePageable)
                .map(IssueMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public IssueResponse getIssue(Long projectId, Long issueId, UserPrincipal principal) {
        authService.requireProject(projectId);
        authService.requireMember(projectId, principal);

        return IssueMapper.toResponse(findScopedIssue(projectId, issueId));
    }

    @Transactional
    public IssueResponse updateIssue(
            Long projectId,
            Long issueId,
            UpdateIssueRequest request,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        ProjectRole role = authService.requireAnyRole(
                projectId, principal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        requireCanEditIssue(issue, role, principal);
        checkExpectedVersion(issue, request.version());

        Map<String, Object> changes = new LinkedHashMap<>();
        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new BadRequestException("Issue title must not be blank");
            }
            String trimmed = request.title().trim();
            if (!trimmed.equals(issue.getTitle())) {
                changes.put("title", trimmed);
                issue.setTitle(trimmed);
            }
        }
        if (request.description() != null) {
            issue.setDescription(trimOrNull(request.description()));
            changes.put("descriptionUpdated", true);
        }
        if (request.issueType() != null && request.issueType() != issue.getIssueType()) {
            changes.put("issueType", request.issueType().name());
            issue.setIssueType(request.issueType());
        }
        if (request.priority() != null && request.priority() != issue.getPriority()) {
            changes.put("priority", request.priority().name());
            issue.setPriority(request.priority());
        }
        if (request.status() != null && request.status() != issue.getStatus()) {
            changes.put("status", request.status().name());
            issue.setStatus(request.status());
        }
        if (request.dueDate() != null && !request.dueDate().equals(issue.getDueDate())) {
            changes.put("dueDate", request.dueDate().toString());
            issue.setDueDate(request.dueDate());
        }

        // Flush immediately so the response returns the incremented @Version and fresh updatedAt.
        Issue saved = issueRepository.saveAndFlush(issue);

        if (!changes.isEmpty()) {
            activityLogService.record(
                    project,
                    saved,
                    findUser(principal.getId()),
                    ActivityType.ISSUE_UPDATED,
                    "Updated issue '" + saved.getTitle() + "'",
                    changes
            );
        }

        return IssueMapper.toResponse(saved);
    }

    @Transactional
    public IssueResponse assignIssue(
            Long projectId,
            Long issueId,
            AssignIssueRequest request,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        authService.requireManager(projectId, principal);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        checkExpectedVersion(issue, request.version());

        Long previousAssigneeId = issue.getAssignee() != null ? issue.getAssignee().getId() : null;
        User assignee = request.assigneeId() != null
                ? resolveProjectMemberUser(projectId, request.assigneeId())
                : null;
        issue.setAssignee(assignee);

        Issue saved = issueRepository.saveAndFlush(issue);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("fromAssigneeId", previousAssigneeId);
        details.put("toAssigneeId", assignee != null ? assignee.getId() : null);
        String desc = assignee != null
                ? "Assigned '" + saved.getTitle() + "' to " + assignee.getName()
                : "Unassigned '" + saved.getTitle() + "'";
        activityLogService.record(project, saved, findUser(principal.getId()), ActivityType.ISSUE_ASSIGNED, desc, details);

        return IssueMapper.toResponse(saved);
    }

    @Transactional
    public IssueResponse updateStatus(
            Long projectId,
            Long issueId,
            UpdateIssueStatusRequest request,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        ProjectRole role = authService.requireAnyRole(
                projectId, principal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        requireCanEditIssue(issue, role, principal);
        checkExpectedVersion(issue, request.version());

        IssueStatus previous = issue.getStatus();
        issue.setStatus(request.status());
        Issue saved = issueRepository.saveAndFlush(issue);

        activityLogService.record(
                project,
                saved,
                findUser(principal.getId()),
                ActivityType.ISSUE_STATUS_CHANGED,
                "Changed status of '" + saved.getTitle() + "' from " + previous + " to " + request.status(),
                Map.of("from", previous.name(), "to", request.status().name())
        );

        return IssueMapper.toResponse(saved);
    }

    @Transactional
    public IssueResponse updatePriority(
            Long projectId,
            Long issueId,
            UpdateIssuePriorityRequest request,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        ProjectRole role = authService.requireAnyRole(
                projectId, principal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        requireCanEditIssue(issue, role, principal);
        checkExpectedVersion(issue, request.version());

        IssuePriority previous = issue.getPriority();
        issue.setPriority(request.priority());
        Issue saved = issueRepository.saveAndFlush(issue);

        activityLogService.record(
                project,
                saved,
                findUser(principal.getId()),
                ActivityType.ISSUE_PRIORITY_CHANGED,
                "Changed priority of '" + saved.getTitle() + "' from " + previous + " to " + request.priority(),
                Map.of("from", previous.name(), "to", request.priority().name())
        );

        return IssueMapper.toResponse(saved);
    }

    @Transactional
    public void deleteIssue(Long projectId, Long issueId, UserPrincipal principal) {
        Project project = authService.requireProject(projectId);
        authService.requireManager(projectId, principal);
        authService.requireActive(project);

        Issue issue = findScopedIssue(projectId, issueId);
        String deletedTitle = issue.getTitle();
        commentRepository.deleteAllByIssueId(issueId);
        activityLogRepository.deleteAllByIssueId(issueId);
        issueRepository.delete(issue);

        // Record deletion as a project-level event (issue = null) so audit trail survives FK cleanup.
        activityLogService.record(
                project,
                null,
                findUser(principal.getId()),
                ActivityType.ISSUE_DELETED,
                "Deleted issue '" + deletedTitle + "'",
                Map.of("deletedIssueId", issueId, "title", deletedTitle)
        );
    }

    private Issue findScopedIssue(Long projectId, Long issueId) {
        return issueRepository.findByIdAndProjectId(issueId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Issue " + issueId + " not found in project " + projectId));
    }

    private User resolveProjectMemberUser(Long projectId, Long userId) {
        if (!projectMemberRepository.existsByProjectIdAndUserId(projectId, userId)) {
            throw new BadRequestException("Assignee must be a member of this project");
        }
        return findUser(userId);
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private void requireCanEditIssue(Issue issue, ProjectRole role, UserPrincipal principal) {
        if (isManagerOrAdmin(role, principal)) {
            return;
        }
        boolean isReporter = issue.getReporter().getId().equals(principal.getId());
        boolean isAssignee = issue.getAssignee() != null
                && issue.getAssignee().getId().equals(principal.getId());
        if (!isReporter && !isAssignee) {
            throw new ForbiddenException("Developers can only update issues they reported or are assigned to");
        }
    }

    private boolean isManagerOrAdmin(ProjectRole role, UserPrincipal principal) {
        return role == ProjectRole.PROJECT_MANAGER || principal.getGlobalRole() == GlobalRole.ADMIN;
    }

    private void checkExpectedVersion(Issue issue, Long expectedVersion) {
        if (expectedVersion != null && !Objects.equals(expectedVersion, issue.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Issue.class, issue.getId());
        }
    }

    private Pageable sanitizePageable(Pageable pageable) {
        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        for (Sort.Order order : pageable.getSort()) {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new BadRequestException("Unsupported sort field: " + order.getProperty());
            }
        }
        return PageRequest.of(pageable.getPageNumber(), size, pageable.getSort());
    }

    private String trimOrNull(String value) {
        return value != null ? value.trim() : null;
    }
}
