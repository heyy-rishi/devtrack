package com.devtrack.service;

import com.devtrack.dto.request.CreateProjectRequest;
import com.devtrack.dto.request.UpdateProjectMemberRoleRequest;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.entity.User;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.ProjectRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.exception.BadRequestException;
import com.devtrack.exception.DuplicateResourceException;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;
import com.devtrack.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests — run in milliseconds with no Spring context or database.
 */
@ExtendWith(MockitoExtension.class)
class ProjectServiceUnitTest {

    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProjectAuthorizationService authService;
    @Mock private ActivityLogService activityLogService;

    @InjectMocks
    private ProjectService projectService;

    private final UserPrincipal pmPrincipal = new UserPrincipal(
            1L, "PM", "pm@devtrack.io", "hash", GlobalRole.USER, true, 0);

    @Test
    void createProjectRejectsDuplicateKeyWithoutSaving() {
        when(projectRepository.existsByProjectKeyIgnoreCase("DEV")).thenReturn(true);

        CreateProjectRequest req = new CreateProjectRequest("DevTrack", "dev", "Desc");
        assertThatThrownBy(() -> projectService.createProject(req, pmPrincipal))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("DEV");

        verify(projectRepository, never()).save(any());
        verify(projectMemberRepository, never()).save(any());
    }

    @Test
    void updateMemberRoleBlocksDemotingLastProjectManager() {
        User owner = new User("PM", "pm@devtrack.io", "hash", GlobalRole.USER);
        Project project = new Project("Core", "CORE", "Desc", owner);
        ProjectMember soleManager = new ProjectMember(project, owner, ProjectRole.PROJECT_MANAGER);

        when(authService.requireProject(10L)).thenReturn(project);
        when(projectMemberRepository.findByProjectIdAndUserId(10L, 1L)).thenReturn(Optional.of(soleManager));
        when(projectMemberRepository.countByProjectIdAndRole(10L, ProjectRole.PROJECT_MANAGER)).thenReturn(1L);

        assertThatThrownBy(() -> projectService.updateMemberRole(
                10L, 1L, new UpdateProjectMemberRoleRequest(ProjectRole.DEVELOPER), pmPrincipal))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("at least one PROJECT_MANAGER");

        verify(projectMemberRepository, never()).save(any());
    }

    @Test
    void archiveProjectRejectsAlreadyArchivedProject() {
        User owner = new User("PM", "pm@devtrack.io", "hash", GlobalRole.USER);
        Project archived = new Project("Legacy", "LEG", "Old", owner);
        archived.setStatus(ProjectStatus.ARCHIVED);

        when(authService.requireProject(20L)).thenReturn(archived);
        doThrow(new BadRequestException("Archived projects cannot be modified"))
                .when(authService).requireActive(archived);

        assertThatThrownBy(() -> projectService.archiveProject(20L, pmPrincipal))
                .isInstanceOf(BadRequestException.class);

        verify(projectRepository, never()).save(any());
    }
}
