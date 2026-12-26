package com.devtrack.repository;

import com.devtrack.dto.response.PriorityCount;
import com.devtrack.dto.response.StatusCount;
import com.devtrack.entity.Issue;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Extends {@link JpaSpecificationExecutor} for dynamic filtering, search, sorting, and pagination.
 * Uses {@link EntityGraph} to load associations in one SQL query without N+1 selects,
 * and typed JPQL constructor projections for backend dashboard analytics.
 */
public interface IssueRepository extends JpaRepository<Issue, Long>, JpaSpecificationExecutor<Issue> {

    @EntityGraph(attributePaths = {"project", "reporter", "assignee"})
    Optional<Issue> findByIdAndProjectId(Long id, Long projectId);

    @Override
    @EntityGraph(attributePaths = {"project", "reporter", "assignee"})
    Page<Issue> findAll(@Nullable Specification<Issue> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"project", "reporter", "assignee"})
    Page<Issue> findAllByProjectId(Long projectId, Pageable pageable);

    @EntityGraph(attributePaths = {"project", "reporter", "assignee"})
    List<Issue> findByAssigneeIdAndProjectIdInOrderByUpdatedAtDesc(
            Long assigneeId, Collection<Long> projectIds, Pageable pageable);

    @EntityGraph(attributePaths = {"project", "reporter", "assignee"})
    List<Issue> findByAssigneeIdOrderByUpdatedAtDesc(Long assigneeId, Pageable pageable);

    long countByProjectId(Long projectId);

    long countByAssigneeId(Long assigneeId);

    long countByAssigneeIdAndProjectIdIn(Long assigneeId, Collection<Long> projectIds);

    @Query("""
            SELECT new com.devtrack.dto.response.StatusCount(i.status, COUNT(i))
            FROM Issue i
            WHERE i.project.id IN :projectIds
            GROUP BY i.status
            """)
    List<StatusCount> countByStatusForProjects(@Param("projectIds") Collection<Long> projectIds);

    @Query("""
            SELECT new com.devtrack.dto.response.PriorityCount(i.priority, COUNT(i))
            FROM Issue i
            WHERE i.project.id IN :projectIds
            GROUP BY i.priority
            """)
    List<PriorityCount> countByPriorityForProjects(@Param("projectIds") Collection<Long> projectIds);

    @Query("""
            SELECT new com.devtrack.dto.response.StatusCount(i.status, COUNT(i))
            FROM Issue i
            GROUP BY i.status
            """)
    List<StatusCount> countByStatusAll();

    @Query("""
            SELECT new com.devtrack.dto.response.PriorityCount(i.priority, COUNT(i))
            FROM Issue i
            GROUP BY i.priority
            """)
    List<PriorityCount> countByPriorityAll();
}
