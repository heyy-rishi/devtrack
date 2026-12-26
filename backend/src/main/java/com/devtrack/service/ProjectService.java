package com.devtrack.service;

import com.devtrack.dto.request.AddProjectMemberRequest;
import com.devtrack.dto.request.CreateProjectRequest;
import com.devtrack.dto.request.UpdateProjectMemberRoleRequest;
import com.devtrack.dto.request.UpdateProjectRequest;
import com.devtrack.dto.response.ProjectMemberResponse;
import com.devtrack.dto.response.ProjectResponse;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.entity.User;
import com.devtrack.enums.ActivityType;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.ProjectRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.exception.BadRequestException;
import com.devtrack.exception.DuplicateResourceException;
import com.devtrack.exception.ResourceNotFoundException;
import com.devtrack.mapper.ProjectMapper;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;
import com.devtrack.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Manages software projects, archiving, project-level membership, and automatic audit logging.
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final ProjectAuthorizationService authService;
    private final ActivityLogService activityLogService;

    public ProjectService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            ProjectAuthorizationService authService,
            ActivityLogService activityLogService
    ) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.authService = authService;
        this.activityLogService = activityLogService;
    }

    @Transactional
    public ProjectResponse createProject(CreateProjectRequest request, UserPrincipal principal) {
        String normalizedKey = request.projectKey().trim().toUpperCase(Locale.ROOT);
        if (projectRepository.existsByProjectKeyIgnoreCase(normalizedKey)) {
            throw new DuplicateResourceException("A project with key '" + normalizedKey + "' already exists");
        }

        User owner = findUser(principal.getId());

        Project project = new Project(
                request.name().trim(),
                normalizedKey,
                request.description() != null ? request.description().trim() : null,
                owner
        );
        Project savedProject = projectRepository.save(project);

        // Creator automatically joins as PROJECT_MANAGER inside the same transaction.
        projectMemberRepository.save(new ProjectMember(savedProject, owner, ProjectRole.PROJECT_MANAGER));

        activityLogService.record(
                savedProject,
                null,
                owner,
                ActivityType.PROJECT_CREATED,
                "Created project '" + savedProject.getName() + "' (" + normalizedKey + ")",
                Map.of("projectKey", normalizedKey)
        );

        return ProjectMapper.toResponse(savedProject, ProjectRole.PROJECT_MANAGER);
    }

    @Transactional(readOnly = true)
    public Page<ProjectResponse> listProjects(UserPrincipal principal, Pageable pageable) {
        if (principal.getGlobalRole() == GlobalRole.ADMIN) {
            Pageable adminPageable = PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    Sort.by(Sort.Direction.DESC, "updatedAt")
            );
            return projectRepository.findAllBy(adminPageable)
                    .map(project -> ProjectMapper.toResponse(
                            project,
                            projectMemberRepository.findByProjectIdAndUserId(project.getId(), principal.getId())
                                    .map(ProjectMember::getRole)
                                    .orElse(null)
                    ));
        }

        return projectMemberRepository.findAllByUserId(principal.getId(), pageable)
                .map(member -> ProjectMapper.toResponse(member.getProject(), member.getRole()));
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(Long projectId, UserPrincipal principal) {
        Project project = authService.requireProject(projectId);
        ProjectRole myRole = authService.requireMember(projectId, principal);
        return ProjectMapper.toResponse(project, myRole);
    }

    @Transactional
    public ProjectResponse updateProject(Long projectId, UpdateProjectRequest request, UserPrincipal principal) {
        Project project = authService.requireProject(projectId);
        ProjectRole myRole = authService.requireManager(projectId, principal);
        authService.requireActive(project);

        project.setName(request.name().trim());
        project.setDescription(request.description() != null ? request.description().trim() : null);
        Project saved = projectRepository.save(project);

        activityLogService.record(
                saved,
                null,
                findUser(principal.getId()),
                ActivityType.PROJECT_UPDATED,
                "Updated project details for '" + saved.getName() + "'",
                Map.of("name", saved.getName())
        );

        return ProjectMapper.toResponse(saved, myRole);
    }

    @Transactional
    public void archiveProject(Long projectId, UserPrincipal principal) {
        Project project = authService.requireProject(projectId);
        authService.requireManager(projectId, principal);
        authService.requireActive(project);

        project.setStatus(ProjectStatus.ARCHIVED);
        projectRepository.save(project);

        activityLogService.record(
                project,
                null,
                findUser(principal.getId()),
                ActivityType.PROJECT_ARCHIVED,
                "Archived project '" + project.getName() + "'",
                null
        );
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> listMembers(Long projectId, UserPrincipal principal) {
        authService.requireProject(projectId);
        authService.requireMember(projectId, principal);

        return projectMemberRepository.findAllByProjectId(projectId).stream()
                .map(ProjectMapper::toMemberResponse)
                .toList();
    }

    @Transactional
    public ProjectMemberResponse addMember(Long projectId, AddProjectMemberRequest request, UserPrincipal principal) {
        Project project = authService.requireProject(projectId);
        authService.requireManager(projectId, principal);
        authService.requireActive(project);

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User userToAdd = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No user found with email: " + normalizedEmail));

        if (projectMemberRepository.existsByProjectIdAndUserId(projectId, userToAdd.getId())) {
            throw new DuplicateResourceException("User is already a member of this project");
        }

        ProjectMember saved = projectMemberRepository.save(new ProjectMember(project, userToAdd, request.role()));

        activityLogService.record(
                project,
                null,
                findUser(principal.getId()),
                ActivityType.MEMBER_ADDED,
                "Added " + userToAdd.getName() + " as " + request.role(),
                Map.of("memberUserId", userToAdd.getId(), "email", normalizedEmail, "role", request.role().name())
        );

        return ProjectMapper.toMemberResponse(saved);
    }

    @Transactional
    public ProjectMemberResponse updateMemberRole(
            Long projectId,
            Long memberUserId,
            UpdateProjectMemberRoleRequest request,
            UserPrincipal principal
    ) {
        Project project = authService.requireProject(projectId);
        authService.requireManager(projectId, principal);
        authService.requireActive(project);

        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, memberUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project member not found"));

        ProjectRole previousRole = member.getRole();
        if (previousRole == ProjectRole.PROJECT_MANAGER
                && request.role() != ProjectRole.PROJECT_MANAGER) {
            ensureNotLastManager(projectId);
        }

        member.setRole(request.role());
        ProjectMember saved = projectMemberRepository.save(member);

        activityLogService.record(
                project,
                null,
                findUser(principal.getId()),
                ActivityType.MEMBER_ROLE_UPDATED,
                "Changed role for " + member.getUser().getName() + " from " + previousRole + " to " + request.role(),
                Map.of("memberUserId", memberUserId, "from", previousRole.name(), "to", request.role().name())
        );

        return ProjectMapper.toMemberResponse(saved);
    }

    @Transactional
    public void removeMember(Long projectId, Long memberUserId, UserPrincipal principal) {
        Project project = authService.requireProject(projectId);
        authService.requireManager(projectId, principal);
        authService.requireActive(project);

        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, memberUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project member not found"));

        if (member.getRole() == ProjectRole.PROJECT_MANAGER) {
            ensureNotLastManager(projectId);
        }

        String removedName = member.getUser().getName();
        ProjectRole removedRole = member.getRole();
        projectMemberRepository.delete(member);

        activityLogService.record(
                project,
                null,
                findUser(principal.getId()),
                ActivityType.MEMBER_REMOVED,
                "Removed " + removedName + " from project",
                Map.of("memberUserId", memberUserId, "role", removedRole.name())
        );
    }

    private void ensureNotLastManager(Long projectId) {
        long managerCount = projectMemberRepository.countByProjectIdAndRole(projectId, ProjectRole.PROJECT_MANAGER);
        if (managerCount <= 1) {
            throw new BadRequestException("A project must have at least one PROJECT_MANAGER");
        }
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
