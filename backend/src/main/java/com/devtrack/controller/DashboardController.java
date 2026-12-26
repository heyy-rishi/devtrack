package com.devtrack.controller;

import com.devtrack.dto.response.DashboardSummaryResponse;
import com.devtrack.security.UserPrincipal;
import com.devtrack.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "Backend-aggregated project and issue analytics")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    @Operation(summary = "Get aggregated analytics across all projects accessible to the user")
    public ResponseEntity<DashboardSummaryResponse> getOverview(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(dashboardService.getOverview(principal));
    }

    @GetMapping("/projects/{projectId}")
    @Operation(summary = "Get aggregated analytics scoped to a single project")
    public ResponseEntity<DashboardSummaryResponse> getProjectDashboard(
            @PathVariable Long projectId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(dashboardService.getProjectDashboard(projectId, principal));
    }
}
