package com.devtrack.concurrency;

import com.devtrack.entity.Issue;
import com.devtrack.entity.Project;
import com.devtrack.entity.User;
import com.devtrack.enums.GlobalRole;
import com.devtrack.enums.IssuePriority;
import com.devtrack.enums.IssueStatus;
import com.devtrack.enums.IssueType;
import com.devtrack.repository.ActivityLogRepository;
import com.devtrack.repository.CommentRepository;
import com.devtrack.repository.IssueRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves JPA {@code @Version} optimistic locking under two genuinely concurrent transactions:
 * both threads read version 0 before either writes; exactly one commits and the other fails cleanly.
 */
@SpringBootTest
@ActiveProfiles("test")
class OptimisticLockingConcurrencyTest {

    @Autowired private ActivityLogRepository activityLogRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private IssueRepository issueRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PlatformTransactionManager txManager;

    @BeforeEach
    void clean() {
        activityLogRepository.deleteAll();
        commentRepository.deleteAll();
        issueRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void twoConcurrentTransactionsUpdatingSameIssueCauseExactlyOneConflict() throws Exception {
        User owner = userRepository.saveAndFlush(new User("Owner", "cc@devtrack.io", "hash", GlobalRole.USER));
        Project project = projectRepository.saveAndFlush(new Project("Core", "CC", "Desc", owner));
        Long issueId = issueRepository.saveAndFlush(
                new Issue(project, "Race condition test", "Desc", IssueType.BUG, IssuePriority.CRITICAL, owner)
        ).getId();

        CountDownLatch bothLoaded = new CountDownLatch(2);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        TransactionTemplate txTemplate = new TransactionTemplate(txManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<?>> futures = List.of(
                    pool.submit(() -> runCompetingUpdate(txTemplate, issueId, IssueStatus.IN_PROGRESS, bothLoaded, successes, conflicts)),
                    pool.submit(() -> runCompetingUpdate(txTemplate, issueId, IssueStatus.RESOLVED, bothLoaded, successes, conflicts))
            );
            for (Future<?> f : futures) {
                f.get();
            }
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);

        Issue reloaded = issueRepository.findById(issueId).orElseThrow();
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    private void runCompetingUpdate(
            TransactionTemplate txTemplate,
            Long issueId,
            IssueStatus targetStatus,
            CountDownLatch bothLoaded,
            AtomicInteger successes,
            AtomicInteger conflicts
    ) {
        try {
            txTemplate.executeWithoutResult(status -> {
                Issue issue = issueRepository.findById(issueId).orElseThrow();
                bothLoaded.countDown();
                try {
                    bothLoaded.await();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(ex);
                }
                issue.setStatus(targetStatus);
                issueRepository.saveAndFlush(issue);
            });
            successes.incrementAndGet();
        } catch (ObjectOptimisticLockingFailureException ex) {
            conflicts.incrementAndGet();
        }
    }
}
