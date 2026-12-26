package com.devtrack.controller;

import com.devtrack.dto.request.AddProjectMemberRequest;
import com.devtrack.dto.request.UpdateProjectMemberRoleRequest;
import com.devtrack.dto.response.ProjectMemberResponse;
import com.devtrack.security.UserPrincipal;
import com.devtrack.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/members")
@Tag(name = "Project Members", description = "Manage project membership and project-level roles")
public class ProjectMemberController {

    private final ProjectService projectService;

    public ProjectMemberController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    @Operation(summary = "List all members of a project")
    public ResponseEntity<List<ProjectMemberResponse>> listMembers(
            @PathVariable Long projectId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(projectService.listMembers(projectId, principal));
    }

    @PostMapping
    @Operation(summary = "Add a user to a project (PROJECT_MANAGER only)")
    public ResponseEntity<ProjectMemberResponse> addMember(
            @PathVariable Long projectId,
            @Valid @RequestBody AddProjectMemberRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.addMember(projectId, request, principal));
    }

    @PatchMapping("/{userId}")
    @Operation(summary = "Update a member's project role (PROJECT_MANAGER only)")
    public ResponseEntity<ProjectMemberResponse> updateMemberRole(
            @PathVariable Long projectId,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateProjectMemberRoleRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(projectService.updateMemberRole(projectId, userId, request, principal));
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "Remove a member from a project (PROJECT_MANAGER only)")
    public ResponseEntity<Void> removeMember(
            @PathVariable Long projectId,
            @PathVariable Long userId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        projectService.removeMember(projectId, userId, principal);
        return ResponseEntity.noContent().build();
    }
}
