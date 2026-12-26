package com.devtrack.service;

import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.ProjectRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.exception.BadRequestException;
import com.devtrack.exception.ForbiddenException;
import com.devtrack.exception.ResourceNotFoundException;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Centralized backend RBAC guard for project-scoped resources.
 * <p>
 * Reused across Projects, Members, Issues, Comments, Activity Logs, and Dashboard services
 * so authorization rules live in exactly one place.
 */
@Service
@Transactional(readOnly = true)
public class ProjectAuthorizationService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;

    public ProjectAuthorizationService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository
    ) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
    }

    public Project requireProject(Long projectId) {
        return projectRepository.findWithOwnerById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    public void requireActive(Project project) {
        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new BadRequestException("Archived projects cannot be modified");
        }
    }

    /**
     * Ensures the caller belongs to the project (or is a global {@code ADMIN}).
     * Returns the caller's {@link ProjectRole}, or {@code null} for a non-member {@code ADMIN}.
     */
    public ProjectRole requireMember(Long projectId, UserPrincipal principal) {
        Optional<ProjectMember> membership =
                projectMemberRepository.findByProjectIdAndUserId(projectId, principal.getId());
        if (membership.isPresent()) {
            return membership.get().getRole();
        }
        if (principal.getGlobalRole() == GlobalRole.ADMIN) {
            return null;
        }
        throw new ForbiddenException("You do not have access to this project");
    }

    /**
     * Ensures the caller holds one of the allowed {@link ProjectRole}s (or is a global {@code ADMIN}).
     */
    public ProjectRole requireAnyRole(Long projectId, UserPrincipal principal, ProjectRole... allowedRoles) {
        Set<ProjectRole> allowed = EnumSet.noneOf(ProjectRole.class);
        for (ProjectRole role : allowedRoles) {
            allowed.add(role);
        }

        Optional<ProjectMember> membership =
                projectMemberRepository.findByProjectIdAndUserId(projectId, principal.getId());
        if (membership.isPresent()) {
            ProjectRole actualRole = membership.get().getRole();
            if (allowed.contains(actualRole)) {
                return actualRole;
            }
            throw new ForbiddenException("Insufficient project permissions for this action");
        }
        if (principal.getGlobalRole() == GlobalRole.ADMIN) {
            return null;
        }
        throw new ForbiddenException("You do not have access to this project");
    }

    public ProjectRole requireManager(Long projectId, UserPrincipal principal) {
        return requireAnyRole(projectId, principal, ProjectRole.PROJECT_MANAGER);
    }
}
