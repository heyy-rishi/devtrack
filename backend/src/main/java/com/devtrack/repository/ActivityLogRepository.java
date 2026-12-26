package com.devtrack.repository;

import com.devtrack.entity.ActivityLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    /**
     * Loads {@code actor} and {@code issue} together for N+1-free project activity feeds.
     */
    @EntityGraph(attributePaths = {"actor", "issue"})
    Page<ActivityLog> findByProjectIdOrderByCreatedAtDesc(Long projectId, Pageable pageable);

    @EntityGraph(attributePaths = {"actor", "issue"})
    Page<ActivityLog> findByIssueIdOrderByCreatedAtDesc(Long issueId, Pageable pageable);

    @EntityGraph(attributePaths = {"actor", "issue"})
    List<ActivityLog> findByProjectIdInOrderByCreatedAtDesc(Collection<Long> projectIds, Pageable pageable);

    @EntityGraph(attributePaths = {"actor", "issue"})
    List<ActivityLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    void deleteAllByIssueId(Long issueId);
}
