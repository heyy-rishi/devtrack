package com.devtrack.repository;

import com.devtrack.entity.Comment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    /**
     * Loads {@code author} in the same SQL query to avoid N+1 selects across comment threads.
     */
    @EntityGraph(attributePaths = "author")
    List<Comment> findByIssueIdOrderByCreatedAtAsc(Long issueId);

    @EntityGraph(attributePaths = {"author", "issue"})
    Optional<Comment> findByIdAndIssueId(Long id, Long issueId);

    void deleteAllByIssueId(Long issueId);
}
