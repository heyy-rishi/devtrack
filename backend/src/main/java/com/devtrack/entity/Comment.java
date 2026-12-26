package com.devtrack.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * Collaboration comment posted by a project member on an {@link Issue}.
 */
@Entity
@Table(
        name = "comments",
        indexes = {
                @Index(name = "idx_comments_issue_created", columnList = "issue_id, created_at")
        }
)
public class Comment extends BaseTimestampEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "issue_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_comments_issue")
    )
    private Issue issue;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "author_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_comments_author")
    )
    private User author;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    protected Comment() {
    }

    public Comment(Issue issue, User author, String content) {
        this.issue = Objects.requireNonNull(issue, "issue must not be null");
        this.author = Objects.requireNonNull(author, "author must not be null");
        this.content = Objects.requireNonNull(content, "content must not be null");
    }

    public Long getId() {
        return id;
    }

    public Issue getIssue() {
        return issue;
    }

    public User getAuthor() {
        return author;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Comment other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
