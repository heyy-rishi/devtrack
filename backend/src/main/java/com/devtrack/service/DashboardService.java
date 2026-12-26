package com.devtrack.service;

import com.devtrack.dto.response.ActivityLogResponse;
import com.devtrack.dto.response.DashboardSummaryResponse;
import com.devtrack.dto.response.IssueResponse;
import com.devtrack.dto.response.PriorityCount;
import com.devtrack.dto.response.StatusCount;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.mapper.CollaborationMapper;
import com.devtrack.mapper.IssueMapper;
import com.devtrack.repository.ActivityLogRepository;
import com.devtrack.repository.IssueRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.security.UserPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Computes dashboard metrics strictly inside MySQL using JPQL {@code GROUP BY} constructor projections
 * so the backend never loads full issue tables into memory just to count them.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final int RECENT_LIMIT = 10;

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final IssueRepository issueRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ProjectAuthorizationService authService;

    public DashboardService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            IssueRepository issueRepository,
            ActivityLogRepository activityLogRepository,
            ProjectAuthorizationService authService
    ) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.issueRepository = issueRepository;
        this.activityLogRepository = activityLogRepository;
        this.authService = authService;
    }

    public DashboardSummaryResponse getOverview(UserPrincipal principal) {
        if (principal.getGlobalRole() == GlobalRole.ADMIN) {
            long totalProjects = projectRepository.count();
            return buildSummary(
                    totalProjects,
                    issueRepository.countByStatusAll(),
                    issueRepository.countByPriorityAll(),
                    issueRepository.countByAssigneeId(principal.getId()),
                    issueRepository.findByAssigneeIdOrderByUpdatedAtDesc(
                            principal.getId(), PageRequest.of(0, RECENT_LIMIT)).stream()
                            .map(IssueMapper::toResponse).toList(),
                    activityLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, RECENT_LIMIT)).stream()
                            .map(CollaborationMapper::toActivityResponse).toList()
            );
        }

        List<Long> projectIds = projectMemberRepository.findProjectIdsByUserId(principal.getId());
        if (projectIds.isEmpty()) {
            // Avoid executing invalid SQL: WHERE project_id IN ()
            return emptySummary();
        }

        return buildSummary(
                projectIds.size(),
                issueRepository.countByStatusForProjects(projectIds),
                issueRepository.countByPriorityForProjects(projectIds),
                issueRepository.countByAssigneeIdAndProjectIdIn(principal.getId(), projectIds),
                issueRepository.findByAssigneeIdAndProjectIdInOrderByUpdatedAtDesc(
                        principal.getId(), projectIds, PageRequest.of(0, RECENT_LIMIT)).stream()
                        .map(IssueMapper::toResponse).toList(),
                activityLogRepository.findByProjectIdInOrderByCreatedAtDesc(
                        projectIds, PageRequest.of(0, RECENT_LIMIT)).stream()
                        .map(CollaborationMapper::toActivityResponse).toList()
        );
    }

    public DashboardSummaryResponse getProjectDashboard(Long projectId, UserPrincipal principal) {
        authService.requireProject(projectId);
        authService.requireMember(projectId, principal);

        List<Long> singleProject = List.of(projectId);
        return buildSummary(
                1L,
                issueRepository.countByStatusForProjects(singleProject),
                issueRepository.countByPriorityForProjects(singleProject),
                issueRepository.countByAssigneeIdAndProjectIdIn(principal.getId(), singleProject),
                issueRepository.findByAssigneeIdAndProjectIdInOrderByUpdatedAtDesc(
                        principal.getId(), singleProject, PageRequest.of(0, RECENT_LIMIT)).stream()
                        .map(IssueMapper::toResponse).toList(),
                activityLogRepository.findByProjectIdInOrderByCreatedAtDesc(
                        singleProject, PageRequest.of(0, RECENT_LIMIT)).stream()
                        .map(CollaborationMapper::toActivityResponse).toList()
        );
    }

    private DashboardSummaryResponse buildSummary(
            long totalProjects,
            List<StatusCount> statusCounts,
            List<PriorityCount> priorityCounts,
            long assignedToMeCount,
            List<IssueResponse> assignedToMe,
            List<ActivityLogResponse> recentActivity
    ) {
        Map<IssueStatus, Long> byStatus = initializedStatusMap();
        long totalIssues = 0L;
        for (StatusCount sc : statusCounts) {
            byStatus.put(sc.status(), sc.count());
            totalIssues += sc.count();
        }

        Map<IssuePriority, Long> byPriority = initializedPriorityMap();
        for (PriorityCount pc : priorityCounts) {
            byPriority.put(pc.priority(), pc.count());
        }

        return new DashboardSummaryResponse(
                totalProjects,
                totalIssues,
                byStatus.get(IssueStatus.OPEN),
                byStatus.get(IssueStatus.IN_PROGRESS),
                byStatus.get(IssueStatus.RESOLVED),
                assignedToMeCount,
                byPriority,
                byStatus,
                assignedToMe,
                recentActivity
        );
    }

    private DashboardSummaryResponse emptySummary() {
        return new DashboardSummaryResponse(
                0L, 0L, 0L, 0L, 0L, 0L,
                initializedPriorityMap(),
                initializedStatusMap(),
                List.of(),
                List.of()
        );
    }

    private Map<IssueStatus, Long> initializedStatusMap() {
        Map<IssueStatus, Long> map = new EnumMap<>(IssueStatus.class);
        for (IssueStatus status : IssueStatus.values()) {
            map.put(status, 0L);
        }
        return map;
    }

    private Map<IssuePriority, Long> initializedPriorityMap() {
        Map<IssuePriority, Long> map = new EnumMap<>(IssuePriority.class);
        for (IssuePriority priority : IssuePriority.values()) {
            map.put(priority, 0L);
        }
        return map;
    }
}
