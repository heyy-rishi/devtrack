package com.devtrack.repository;

import com.devtrack.entity.Issue;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

/**
 * Reusable JPA {@link Specification} builders for dynamic issue filtering and search.
 * Avoids writing dozens of combinatorial derived repository methods.
 */
public final class IssueSpecifications {

    private IssueSpecifications() {
    }

    public static Specification<Issue> build(
            Long projectId,
            IssueStatus status,
            IssuePriority priority,
            IssueType issueType,
            Long assigneeId,
            String search
    ) {
        Specification<Issue> spec = (root, query, cb) -> cb.equal(root.get("project").get("id"), projectId);

        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (priority != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("priority"), priority));
        }
        if (issueType != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("issueType"), issueType));
        }
        if (assigneeId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("assignee").get("id"), assigneeId));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
            ));
        }
        return spec;
    }
}
