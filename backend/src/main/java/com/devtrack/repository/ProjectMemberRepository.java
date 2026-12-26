package com.devtrack.repository;

import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.ProjectRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {

    Optional<ProjectMember> findByProjectIdAndUserId(Long projectId, Long userId);

    boolean existsByProjectIdAndUserId(Long projectId, Long userId);

    long countByProjectIdAndRole(Long projectId, ProjectRole role);

    /**
     * Fetches {@code user} in the same SQL query to avoid N+1 selects when listing members.
     */
    @EntityGraph(attributePaths = "user")
    List<ProjectMember> findAllByProjectId(Long projectId);

    List<ProjectMember> findAllByUserId(Long userId);

    /**
     * Fetches {@code project} and its {@code owner} together for N+1-free "My Projects" pagination.
     */
    @EntityGraph(attributePaths = {"project", "project.owner"})
    Page<ProjectMember> findAllByUserId(Long userId, Pageable pageable);

    void deleteByProjectIdAndUserId(Long projectId, Long userId);

    @Query("SELECT pm.project.id FROM ProjectMember pm WHERE pm.user.id = :userId")
    List<Long> findProjectIdsByUserId(@Param("userId") Long userId);
}
