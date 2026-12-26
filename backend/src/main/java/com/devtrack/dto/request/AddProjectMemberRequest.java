package com.devtrack.dto.request;

import com.devtrack.enums.ProjectRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AddProjectMemberRequest(
        @NotBlank(message = "Member email is required")
        @Email(message = "Member email must be valid")
        String email,

        @NotNull(message = "Project role is required")
        ProjectRole role
) {
}
