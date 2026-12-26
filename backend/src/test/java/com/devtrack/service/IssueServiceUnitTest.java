package com.devtrack.service;

import com.devtrack.dto.request.CreateIssueRequest;
import com.devtrack.dto.request.UpdateIssueStatusRequest;
import com.devtrack.entity.Issue;
import com.devtrack.entity.Project;
import com.devtrack.entity.User;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
import com.devtrack.enums.ProjectRole;
import com.devtrack.exception.BadRequestException;
import com.devtrack.exception.ForbiddenException;
import com.devtrack.repository.ActivityLogRepository;
import com.devtrack.repository.CommentRepository;
import com.devtrack.repository.IssueRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.UserRepository;
import com.devtrack.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests for {@link IssueService} business rules.
 */
@ExtendWith(MockitoExtension.class)
class IssueServiceUnitTest {

    @Mock private IssueRepository issueRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private CommentRepository commentRepository;
    @Mock private ActivityLogRepository activityLogRepository;
    @Mock private ProjectAuthorizationService authService;
    @Mock private ActivityLogService activityLogService;

    @InjectMocks
    private IssueService issueService;

    private final UserPrincipal pmPrincipal = new UserPrincipal(
            1L, "PM", "pm@devtrack.io", "hash", GlobalRole.USER, true, 0);
    private final UserPrincipal devPrincipal = new UserPrincipal(
            2L, "Dev", "dev@devtrack.io", "hash", GlobalRole.USER, true, 0);

    @Test
    void createIssueRejectsNonMemberAssignee() {
        User pm = userWithId(1L, "PM");
        Project project = new Project("Core", "CORE", "Desc", pm);

        when(authService.requireProject(10L)).thenReturn(project);
        when(authService.requireAnyRole(10L, pmPrincipal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER))
                .thenReturn(ProjectRole.PROJECT_MANAGER);
        when(userRepository.findById(1L)).thenReturn(Optional.of(pm));
        when(projectMemberRepository.existsByProjectIdAndUserId(10L, 99L)).thenReturn(false);

        CreateIssueRequest req = new CreateIssueRequest(
                "Bug", "Details", IssueType.BUG, IssuePriority.HIGH, 99L, null);

        assertThatThrownBy(() -> issueService.createIssue(10L, req, pmPrincipal))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("member of this project");

        verify(issueRepository, never()).saveAndFlush(any());
    }

    @Test
    void developerCannotAssignIssueAtCreation() {
        User dev = userWithId(2L, "Dev");
        Project project = new Project("Core", "CORE", "Desc", dev);

        when(authService.requireProject(10L)).thenReturn(project);
        when(authService.requireAnyRole(10L, devPrincipal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER))
                .thenReturn(ProjectRole.DEVELOPER);
        when(userRepository.findById(2L)).thenReturn(Optional.of(dev));

        CreateIssueRequest req = new CreateIssueRequest(
                "Task", "Details", IssueType.TASK, IssuePriority.LOW, 2L, null);

        assertThatThrownBy(() -> issueService.createIssue(10L, req, devPrincipal))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void updateStatusThrowsOptimisticLockWhenClientVersionIsStale() {
        User pm = userWithId(1L, "PM");
        Project project = new Project("Core", "CORE", "Desc", pm);
        Issue issue = new Issue(project, "Title", "Desc", IssueType.TASK, IssuePriority.MEDIUM, pm);
        ReflectionTestUtils.setField(issue, "id", 55L);
        ReflectionTestUtils.setField(issue, "version", 3L);

        when(authService.requireProject(10L)).thenReturn(project);
        when(authService.requireAnyRole(10L, pmPrincipal, ProjectRole.PROJECT_MANAGER, ProjectRole.DEVELOPER))
                .thenReturn(ProjectRole.PROJECT_MANAGER);
        when(issueRepository.findByIdAndProjectId(55L, 10L)).thenReturn(Optional.of(issue));

        assertThatThrownBy(() -> issueService.updateStatus(
                10L, 55L, new UpdateIssueStatusRequest(IssueStatus.RESOLVED, 2L), pmPrincipal))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        verify(issueRepository, never()).saveAndFlush(any());
    }

    @Test
    void listIssuesRejectsDisallowedSortProperty() {
        PageRequest badPage = PageRequest.of(0, 10, Sort.by("reporter.passwordHash"));

        assertThatThrownBy(() -> issueService.listIssues(
                10L, null, null, null, null, null, badPage, pmPrincipal))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field");
    }

    private User userWithId(Long id, String name) {
        User u = new User(name, name.toLowerCase() + "@devtrack.io", "hash", GlobalRole.USER);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }
}
