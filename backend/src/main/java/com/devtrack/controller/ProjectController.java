package com.devtrack.controller;

import com.devtrack.dto.request.CreateProjectRequest;
import com.devtrack.dto.request.UpdateProjectRequest;
import com.devtrack.dto.response.ProjectResponse;
import com.devtrack.security.UserPrincipal;
import com.devtrack.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Projects", description = "Create, view, update, and archive software projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    @Operation(summary = "Create a new project (creator becomes PROJECT_MANAGER)")
    public ResponseEntity<ProjectResponse> createProject(
            @Valid @RequestBody CreateProjectRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.createProject(request, principal));
    }

    @GetMapping
    @Operation(summary = "List projects accessible to the authenticated user")
    public ResponseEntity<Page<ProjectResponse>> listProjects(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20, sort = "joinedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(projectService.listProjects(principal, pageable));
    }

    @GetMapping("/{projectId}")
    @Operation(summary = "Get details for a specific project")
    public ResponseEntity<ProjectResponse> getProject(
            @PathVariable Long projectId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(projectService.getProject(projectId, principal));
    }

    @PatchMapping("/{projectId}")
    @Operation(summary = "Update project details (PROJECT_MANAGER only)")
    public ResponseEntity<ProjectResponse> updateProject(
            @PathVariable Long projectId,
            @Valid @RequestBody UpdateProjectRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(projectService.updateProject(projectId, request, principal));
    }

    @DeleteMapping("/{projectId}")
    @Operation(summary = "Archive a project (PROJECT_MANAGER only)")
    public ResponseEntity<Void> archiveProject(
            @PathVariable Long projectId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        projectService.archiveProject(projectId, principal);
        return ResponseEntity.noContent().build();
    }
}
