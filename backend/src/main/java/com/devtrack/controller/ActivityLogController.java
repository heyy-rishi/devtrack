package com.devtrack.controller;

import com.devtrack.dto.response.ActivityLogResponse;
import com.devtrack.security.UserPrincipal;
import com.devtrack.service.ActivityLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
@Tag(name = "Activity Logs", description = "Read-only audit timeline generated automatically by the backend")
public class ActivityLogController {

    private final ActivityLogService activityLogService;

    public ActivityLogController(ActivityLogService activityLogService) {
        this.activityLogService = activityLogService;
    }

    @GetMapping("/activities")
    @Operation(summary = "Get paginated project activity feed (newest first)")
    public ResponseEntity<Page<ActivityLogResponse>> getProjectActivities(
            @PathVariable Long projectId,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(activityLogService.getProjectActivities(projectId, pageable, principal));
    }

    @GetMapping("/issues/{issueId}/activities")
    @Operation(summary = "Get paginated activity history for a specific issue")
    public ResponseEntity<Page<ActivityLogResponse>> getIssueActivities(
            @PathVariable Long projectId,
            @PathVariable Long issueId,
            @PageableDefault(size = 20) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(activityLogService.getIssueActivities(projectId, issueId, pageable, principal));
    }
}
