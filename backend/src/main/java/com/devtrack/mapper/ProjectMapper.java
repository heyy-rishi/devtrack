package com.devtrack.mapper;

import com.devtrack.dto.response.ProjectMemberResponse;
import com.devtrack.dto.response.ProjectResponse;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.ProjectRole;

public final class ProjectMapper {

    private ProjectMapper() {
    }

    public static ProjectResponse toResponse(Project project, ProjectRole myRole) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getProjectKey(),
                project.getDescription(),
                project.getOwner().getId(),
                project.getOwner().getName(),
                project.getStatus(),
                myRole,
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }

    public static ProjectMemberResponse toMemberResponse(ProjectMember member) {
        return new ProjectMemberResponse(
                member.getId(),
                member.getUser().getId(),
                member.getUser().getName(),
                member.getUser().getEmail(),
                member.getRole(),
                member.getJoinedAt()
        );
    }
}
