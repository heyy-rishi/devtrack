package com.devtrack.service;

import com.devtrack.dto.response.ActivityLogResponse;
import com.devtrack.entity.ActivityLog;
import com.devtrack.entity.Issue;
import com.devtrack.entity.Project;
import com.devtrack.entity.User;
import com.devtrack.enums.ActivityType;
import com.devtrack.exception.ResourceNotFoundException;
import com.devtrack.mapper.CollaborationMapper;
import com.devtrack.repository.ActivityLogRepository;
import com.devtrack.repository.IssueRepository;
import com.devtrack.security.UserPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Automatically records immutable audit events inside the caller's transaction
 * and exposes read-only paginated timelines for projects and issues.
 */
@Service
public class ActivityLogService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ActivityLogRepository activityLogRepository;
    private final IssueRepository issueRepository;
    private final ProjectAuthorizationService authService;
    private final ObjectMapper objectMapper;

    public ActivityLogService(
            ActivityLogRepository activityLogRepository,
            IssueRepository issueRepository,
            ProjectAuthorizationService authService,
            ObjectMapper objectMapper
    ) {
        this.activityLogRepository = activityLogRepository;
        this.issueRepository = issueRepository;
        this.authService = authService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(
            Project project,
            Issue issue,
            User actor,
            ActivityType type,
            String description,
            Map<String, Object> details
    ) {
        String detailsJson = serializeDetails(details);
        ActivityLog entry = new ActivityLog(project, issue, actor, type, description, detailsJson);
        activityLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public Page<ActivityLogResponse> getProjectActivities(
            Long projectId,
            Pageable pageable,
            UserPrincipal principal
    ) {
        authService.requireProject(projectId);
        authService.requireMember(projectId, principal);

        Pageable safe = PageRequest.of(
                pageable.getPageNumber(),
                Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE)
        );
        return activityLogRepository.findByProjectIdOrderByCreatedAtDesc(projectId, safe)
                .map(CollaborationMapper::toActivityResponse);
    }

    @Transactional(readOnly = true)
    public Page<ActivityLogResponse> getIssueActivities(
            Long projectId,
            Long issueId,
            Pageable pageable,
            UserPrincipal principal
    ) {
        authService.requireProject(projectId);
        authService.requireMember(projectId, principal);

        if (issueRepository.findByIdAndProjectId(issueId, projectId).isEmpty()) {
            throw new ResourceNotFoundException("Issue " + issueId + " not found in project " + projectId);
        }

        Pageable safe = PageRequest.of(
                pageable.getPageNumber(),
                Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE)
        );
        return activityLogRepository.findByIssueIdOrderByCreatedAtDesc(issueId, safe)
                .map(CollaborationMapper::toActivityResponse);
    }

    private String serializeDetails(Map<String, Object> details) {
        if (details == null || details.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }
}
