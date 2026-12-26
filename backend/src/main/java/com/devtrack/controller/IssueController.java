package com.devtrack.controller;

import com.devtrack.dto.request.AssignIssueRequest;
import com.devtrack.dto.request.CreateIssueRequest;
import com.devtrack.dto.request.UpdateIssuePriorityRequest;
import com.devtrack.dto.request.UpdateIssueRequest;
import com.devtrack.dto.request.UpdateIssueStatusRequest;
import com.devtrack.dto.response.IssueResponse;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
import com.devtrack.security.UserPrincipal;
import com.devtrack.service.IssueService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/issues")
@Tag(name = "Issues", description = "Create, filter, search, assign, and manage project issues")
public class IssueController {

    private final IssueService issueService;

    public IssueController(IssueService issueService) {
        this.issueService = issueService;
    }

    @PostMapping
    @Operation(summary = "Create a new issue in a project (PROJECT_MANAGER or DEVELOPER)")
    public ResponseEntity<IssueResponse> createIssue(
            @PathVariable Long projectId,
            @Valid @RequestBody CreateIssueRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(issueService.createIssue(projectId, request, principal));
    }

    @GetMapping
    @Operation(summary = "List, filter, search, sort, and paginate issues within a project")
    public ResponseEntity<Page<IssueResponse>> listIssues(
            @PathVariable Long projectId,
            @RequestParam(required = false) IssueStatus status,
            @RequestParam(required = false) IssuePriority priority,
            @RequestParam(required = false) IssueType issueType,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(issueService.listIssues(
                projectId, status, priority, issueType, assigneeId, search, pageable, principal));
    }

    @GetMapping("/{issueId}")
    @Operation(summary = "Get details for a specific issue within a project")
    public ResponseEntity<IssueResponse> getIssue(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(issueService.getIssue(projectId, issueId, principal));
    }

    @PatchMapping("/{issueId}")
    @Operation(summary = "Update issue details (PM, reporter, or assignee)")
    public ResponseEntity<IssueResponse> updateIssue(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @Valid @RequestBody UpdateIssueRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(issueService.updateIssue(projectId, issueId, request, principal));
    }

    @PatchMapping("/{issueId}/assignee")
    @Operation(summary = "Assign or unassign an issue (PROJECT_MANAGER only)")
    public ResponseEntity<IssueResponse> assignIssue(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @RequestBody AssignIssueRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(issueService.assignIssue(projectId, issueId, request, principal));
    }

    @PatchMapping("/{issueId}/status")
    @Operation(summary = "Change issue status (PM, reporter, or assignee)")
    public ResponseEntity<IssueResponse> updateStatus(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @Valid @RequestBody UpdateIssueStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(issueService.updateStatus(projectId, issueId, request, principal));
    }

    @PatchMapping("/{issueId}/priority")
    @Operation(summary = "Change issue priority (PM, reporter, or assignee)")
    public ResponseEntity<IssueResponse> updatePriority(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @Valid @RequestBody UpdateIssuePriorityRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(issueService.updatePriority(projectId, issueId, request, principal));
    }

    @DeleteMapping("/{issueId}")
    @Operation(summary = "Delete an issue (PROJECT_MANAGER only)")
    public ResponseEntity<Void> deleteIssue(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        issueService.deleteIssue(projectId, issueId, principal);
        return ResponseEntity.noContent().build();
    }
}
