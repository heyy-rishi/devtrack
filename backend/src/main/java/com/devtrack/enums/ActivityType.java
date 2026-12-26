package com.devtrack.enums;

/**
 * Types of auditable events recorded automatically in {@code activity_logs}.
 */
public enum ActivityType {
    PROJECT_CREATED,
    PROJECT_UPDATED,
    PROJECT_ARCHIVED,
    MEMBER_ADDED,
    MEMBER_REMOVED,
    MEMBER_ROLE_UPDATED,
    ISSUE_CREATED,
    ISSUE_UPDATED,
    ISSUE_ASSIGNED,
    ISSUE_STATUS_CHANGED,
    ISSUE_PRIORITY_CHANGED,
    ISSUE_DELETED,
    COMMENT_ADDED,
    COMMENT_UPDATED,
    COMMENT_DELETED
}
