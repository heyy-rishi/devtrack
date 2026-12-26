package com.devtrack.repository;

import com.devtrack.config.JpaAuditingConfig;
import com.devtrack.entity.ActivityLog;
import com.devtrack.entity.Comment;
import com.devtrack.entity.Issue;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.entity.User;
import com.devtrack.enums.ActivityType;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
import com.devtrack.enums.ProjectRole;
import com.devtrack.enums.ProjectStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(JpaAuditingConfig.class)
@ActiveProfiles("test")
class DevTrackRepositoryTests {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectMemberRepository projectMemberRepository;

    @Autowired
    private IssueRepository issueRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Test
    void persistsAllEntitiesWithAuditingAndRelationships() {
        User manager = userRepository.saveAndFlush(
                new User("Asha Verma", "asha@devtrack.io", "hashed-pw-1", GlobalRole.USER));
        User developer = userRepository.saveAndFlush(
                new User("Rishi Dangi", "rishi@devtrack.io", "hashed-pw-2", GlobalRole.USER));

        assertThat(manager.getId()).isNotNull();
        assertThat(manager.getCreatedAt()).isNotNull();
        assertThat(manager.getUpdatedAt()).isNotNull();
        assertThat(manager.getTokenVersion()).isZero();
        assertThat(manager.isActive()).isTrue();
        assertThat(userRepository.findByEmailIgnoreCase("ASHA@DEVTRACK.IO")).contains(manager);

        Project project = projectRepository.saveAndFlush(
                new Project("DevTrack Core", "DEV", "Core platform API", manager));
        assertThat(project.getStatus()).isEqualTo(ProjectStatus.ACTIVE);
        assertThat(project.getCreatedAt()).isNotNull();
        assertThat(projectRepository.findByProjectKeyIgnoreCase("dev")).contains(project);

        ProjectMember pmMembership = projectMemberRepository.saveAndFlush(
                new ProjectMember(project, manager, ProjectRole.PROJECT_MANAGER));
        projectMemberRepository.saveAndFlush(
                new ProjectMember(project, developer, ProjectRole.DEVELOPER));

        assertThat(pmMembership.getJoinedAt()).isNotNull();
        assertThat(projectMemberRepository.findByProjectIdAndUserId(project.getId(), developer.getId()))
                .get()
                .extracting(ProjectMember::getRole)
                .isEqualTo(ProjectRole.DEVELOPER);
        assertThat(projectMemberRepository.findAllByProjectId(project.getId())).hasSize(2);

        Issue issue = new Issue(
                project,
                "Fix JWT expiration check",
                "Reject expired tokens with 401",
                IssueType.BUG,
                IssuePriority.HIGH,
                manager
        );
        issue.setAssignee(developer);
        issue.setDueDate(LocalDate.of(2027, 1, 15));
        issue = issueRepository.saveAndFlush(issue);

        assertThat(issue.getStatus()).isEqualTo(IssueStatus.OPEN);
        assertThat(issue.getVersion()).isZero();
        assertThat(issueRepository.findByIdAndProjectId(issue.getId(), project.getId())).contains(issue);
        assertThat(issueRepository.countByProjectId(project.getId())).isEqualTo(1L);
        assertThat(issueRepository.countByAssigneeId(developer.getId())).isEqualTo(1L);

        Comment c1 = commentRepository.saveAndFlush(new Comment(issue, manager, "Reproduced on staging"));
        Comment c2 = commentRepository.saveAndFlush(new Comment(issue, developer, "Working on a fix"));
        List<Comment> thread = commentRepository.findByIssueIdOrderByCreatedAtAsc(issue.getId());
        assertThat(thread).containsExactly(c1, c2);

        // Project-level event (issue == null) and issue-level event
        activityLogRepository.saveAndFlush(new ActivityLog(
                project, null, manager, ActivityType.PROJECT_CREATED, "Created project DEV", null));
        activityLogRepository.saveAndFlush(new ActivityLog(
                project, issue, manager, ActivityType.ISSUE_CREATED, "Created issue Fix JWT expiration check",
                "{\"priority\":\"HIGH\"}"));

        Page<ActivityLog> projectFeed = activityLogRepository.findByProjectIdOrderByCreatedAtDesc(
                project.getId(), PageRequest.of(0, 10));
        Page<ActivityLog> issueFeed = activityLogRepository.findByIssueIdOrderByCreatedAtDesc(
                issue.getId(), PageRequest.of(0, 10));

        assertThat(projectFeed.getTotalElements()).isEqualTo(2L);
        assertThat(issueFeed.getTotalElements()).isEqualTo(1L);
    }

    @Test
    void enforcesUniqueUserEmail() {
        userRepository.saveAndFlush(new User("User One", "dup@devtrack.io", "hash", GlobalRole.USER));

        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User("User Two", "dup@devtrack.io", "hash", GlobalRole.USER)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enforcesUniqueProjectKey() {
        User owner = userRepository.saveAndFlush(new User("Owner", "owner@devtrack.io", "hash", GlobalRole.USER));
        projectRepository.saveAndFlush(new Project("Alpha", "ALPHA", "First", owner));

        assertThatThrownBy(() -> projectRepository.saveAndFlush(
                new Project("Alpha Clone", "ALPHA", "Duplicate key", owner)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enforcesUniqueProjectMembership() {
        User owner = userRepository.saveAndFlush(new User("Owner", "member@devtrack.io", "hash", GlobalRole.USER));
        Project project = projectRepository.saveAndFlush(new Project("Beta", "BETA", "Project", owner));
        projectMemberRepository.saveAndFlush(new ProjectMember(project, owner, ProjectRole.PROJECT_MANAGER));

        assertThatThrownBy(() -> projectMemberRepository.saveAndFlush(
                new ProjectMember(project, owner, ProjectRole.DEVELOPER)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void incrementsIssueVersionOnUpdate() {
        User owner = userRepository.saveAndFlush(
                new User("Owner", "owner@devtrack.io", "hash", GlobalRole.USER));
        Project project = projectRepository.saveAndFlush(
                new Project("Core", "CORE", "Desc", owner));
        Issue issue = issueRepository.saveAndFlush(
                new Issue(project, "Add pagination", "Details", IssueType.FEATURE, IssuePriority.MEDIUM, owner));

        assertThat(issue.getVersion()).isZero();

        issue.setStatus(IssueStatus.IN_PROGRESS);
        Issue updated = issueRepository.saveAndFlush(issue);

        assertThat(updated.getVersion()).isEqualTo(1L);
    }
}
