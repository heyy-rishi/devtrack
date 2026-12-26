package com.devtrack.dto.request;

import com.devtrack.enums.ProjectRole;
import jakarta.validation.constraints.NotNull;

public record UpdateProjectMemberRoleRequest(
        @NotNull(message = "Project role is required")
        ProjectRole role
) {
}
