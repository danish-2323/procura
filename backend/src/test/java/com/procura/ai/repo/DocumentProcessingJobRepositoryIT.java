package com.procura.ai.repo;

import com.procura.ai.domain.DocumentProcessingJob;
import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.domain.InvoiceDocument;
import com.procura.ai.domain.JobStage;
import com.procura.user.domain.Role;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DocumentProcessingJobRepositoryIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("procura_test")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private DocumentProcessingJobRepository jobRepository;

    @Autowired
    private InvoiceDocumentRepository documentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private com.procura.user.repo.RoleRepository roleRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private User testUser;
    private InvoiceDocument testDoc;

    @BeforeEach
    void setUp() {
        transactionTemplate.executeWithoutResult(status -> {
            Role role = roleRepository.findByName("SUPER_ADMIN")
                .orElseGet(() -> roleRepository.save(Role.builder().name("SUPER_ADMIN").build()));

            testUser = userRepository.save(User.builder()
                .email("tester-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hashed")
                .fullName("Integration Tester")
                .role(role)
                .build());

            testDoc = documentRepository.save(InvoiceDocument.builder()
                .documentUuid("DOC-" + UUID.randomUUID())
                .originalFilename("invoice.pdf")
                .storagePath("invoices/test.pdf")
                .contentType("application/pdf")
                .fileSizeBytes(1024L)
                .sha256Hash("hash-" + UUID.randomUUID())
                .status(DocumentStatus.QUEUED)
                .uploadedBy(testUser)
                .build());
        });
    }

    @AfterEach
    void tearDown() {
        transactionTemplate.executeWithoutResult(status -> {
            if (testDoc != null && testDoc.getId() != null) {
                jobRepository.findByDocumentId(testDoc.getId()).ifPresent(jobRepository::delete);
                documentRepository.deleteById(testDoc.getId());
            }
            if (testUser != null && testUser.getId() != null) {
                userRepository.deleteById(testUser.getId());
            }
        });
    }

    private DocumentProcessingJob saveCommittedJob(DocumentProcessingJob job) {
        return transactionTemplate.execute(status -> jobRepository.saveAndFlush(job));
    }

    @Test
    @DisplayName("Fresh queued job can be claimed atomically and increments lease_version to 1")
    void shouldClaimFreshJobAtomically() {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.QUEUED)
            .leaseVersion(0L)
            .build());

        String workerId = "WORKER-1";
        String token = UUID.randomUUID().toString();

        int claimed = jobRepository.claimFreshJobAtomically(job.getId(), workerId, token, 180);
        assertThat(claimed).isEqualTo(1);

        DocumentProcessingJob updated = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(updated.getStage()).isEqualTo(JobStage.OCR_PROCESSING);
        assertThat(updated.getClaimedBy()).isEqualTo(workerId);
        assertThat(updated.getLeaseToken()).isEqualTo(token);
        assertThat(updated.getLeaseVersion()).isEqualTo(1L);
        assertThat(updated.getLeaseExpiresAt()).isAfter(Instant.now());
    }

    @Test
    @DisplayName("Concurrent workers competing for fresh job: exactly one succeeds")
    void shouldEnsureSingleWinnerInConcurrentFreshClaims() throws Exception {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.QUEUED)
            .leaseVersion(0L)
            .build());

        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threads; i++) {
            final String worker = "WORKER-" + i;
            final String token = UUID.randomUUID().toString();
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                return jobRepository.claimFreshJobAtomically(job.getId(), worker, token, 180);
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);

        int totalSuccess = 0;
        for (Future<Integer> f : futures) {
            totalSuccess += f.get();
        }

        assertThat(totalSuccess).isEqualTo(1);
    }

    @Test
    @DisplayName("Heartbeat renewal extends lease_expires_at without incrementing lease_version")
    void heartbeatShouldNotIncrementLeaseVersion() {
        Instant initialExpiry = Instant.now().plusSeconds(60);
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.OCR_PROCESSING)
            .leaseToken("token-abc")
            .leaseVersion(1L)
            .leaseExpiresAt(initialExpiry)
            .build());

        int renewed = jobRepository.renewLeaseHeartbeat(job.getId(), "token-abc", 1L, 300);
        assertThat(renewed).isEqualTo(1);

        DocumentProcessingJob updated = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(updated.getLeaseVersion()).isEqualTo(1L);
        assertThat(updated.getLeaseToken()).isEqualTo("token-abc");
        assertThat(updated.getLeaseExpiresAt()).isAfter(initialExpiry);
    }

    @Test
    @DisplayName("Stale expired job is reclaimed with incremented lease_version and retry_count")
    void shouldReclaimStaleJobAtomically() {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.OCR_PROCESSING)
            .leaseToken("expired-token")
            .leaseVersion(1L)
            .leaseExpiresAt(Instant.now().minusSeconds(10))
            .retryCount(0)
            .maxRetries(2)
            .build());

        String newWorker = "WORKER-2";
        String newToken = UUID.randomUUID().toString();

        int reclaimed = jobRepository.reclaimStaleJobAtomically(job.getId(), newWorker, newToken, 180);
        assertThat(reclaimed).isEqualTo(1);

        DocumentProcessingJob updated = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(updated.getLeaseVersion()).isEqualTo(2L);
        assertThat(updated.getRetryCount()).isEqualTo(1);
        assertThat(updated.getClaimedBy()).isEqualTo(newWorker);
        assertThat(updated.getLeaseToken()).isEqualTo(newToken);
    }

    @Test
    @DisplayName("Concurrent workers competing to reclaim stale job: exactly one succeeds")
    void shouldEnsureSingleWinnerInConcurrentStaleReclaims() throws Exception {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.AI_EXTRACTION)
            .leaseToken("expired-token")
            .leaseVersion(1L)
            .leaseExpiresAt(Instant.now().minusSeconds(10))
            .retryCount(0)
            .maxRetries(3)
            .build());

        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threads; i++) {
            final String worker = "RECLAIM-WORKER-" + i;
            final String token = UUID.randomUUID().toString();
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await();
                return jobRepository.reclaimStaleJobAtomically(job.getId(), worker, token, 180);
            }));
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);

        int totalSuccess = 0;
        for (Future<Integer> f : futures) {
            totalSuccess += f.get();
        }

        assertThat(totalSuccess).isEqualTo(1);
        DocumentProcessingJob updated = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(updated.getLeaseVersion()).isEqualTo(2L);
        assertThat(updated.getRetryCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Worker mutation is rejected if lease is expired even before another worker reclaims")
    void shouldRejectMutationWhenLeaseExpired() {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.OCR_PROCESSING)
            .leaseToken("my-token")
            .leaseVersion(1L)
            .leaseExpiresAt(Instant.now().minusSeconds(5))
            .build());

        assertThat(jobRepository.completeJobFenced(job.getId(), "my-token", 1L)).isEqualTo(0);
        assertThat(jobRepository.updateStageFenced(job.getId(), JobStage.AI_EXTRACTION.name(), "my-token", 1L)).isEqualTo(0);
        assertThat(jobRepository.scheduleRetryFenced(job.getId(), "my-token", 1L, 15, "expired")).isEqualTo(0);
        assertThat(jobRepository.failJobFenced(job.getId(), "my-token", 1L, "expired")).isEqualTo(0);
    }

    @Test
    @DisplayName("Old worker is rejected after newer worker reclaims job")
    void shouldRejectOldWorkerAfterReclaim() {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.OCR_PROCESSING)
            .leaseToken("worker-a-token")
            .leaseVersion(1L)
            .leaseExpiresAt(Instant.now().minusSeconds(5))
            .build());

        int reclaimed = jobRepository.reclaimStaleJobAtomically(job.getId(), "WORKER-B", "worker-b-token", 180);
        assertThat(reclaimed).isEqualTo(1);

        int workerAComplete = jobRepository.completeJobFenced(job.getId(), "worker-a-token", 1L);
        assertThat(workerAComplete).isEqualTo(0);

        int workerBComplete = jobRepository.completeJobFenced(job.getId(), "worker-b-token", 2L);
        assertThat(workerBComplete).isEqualTo(1);
    }

    @Test
    @DisplayName("Scheduled retry defers next_attempt_at with PostgreSQL interval, clears lease, and enforces fencing")
    void shouldScheduleRetryWithPostgresIntervalAndClearLease() {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.AI_EXTRACTION)
            .claimedBy("WORKER-1")
            .claimedAt(Instant.now())
            .leaseToken("active-token")
            .leaseVersion(1L)
            .leaseExpiresAt(Instant.now().plusSeconds(120))
            .retryCount(0)
            .maxRetries(3)
            .build());

        int scheduled = jobRepository.scheduleRetryFenced(job.getId(), "active-token", 1L, 30, "Rate limit 429");
        assertThat(scheduled).isEqualTo(1);

        DocumentProcessingJob updated = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(updated.getStage()).isEqualTo(JobStage.QUEUED);
        assertThat(updated.getRetryCount()).isEqualTo(1);
        assertThat(updated.getNextAttemptAt()).isAfter(Instant.now().plusSeconds(10));
        assertThat(updated.getClaimedBy()).isNull();
        assertThat(updated.getLeaseToken()).isNull();
        assertThat(updated.getLeaseExpiresAt()).isNull();
        assertThat(jobRepository.findEligibleJobIdsForWorker(10)).doesNotContain(job.getId());
    }

    @Test
    @DisplayName("Retry exhaustion permanently transitions stale job to FAILED and clears lease attributes")
    void shouldExhaustJobWhenMaxRetriesReached() {
        DocumentProcessingJob job = saveCommittedJob(DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID())
            .document(testDoc)
            .stage(JobStage.OCR_PROCESSING)
            .leaseToken("token-limit")
            .leaseVersion(2L)
            .leaseExpiresAt(Instant.now().minusSeconds(10))
            .retryCount(2)
            .maxRetries(2)
            .build());

        int reclaimed = jobRepository.reclaimStaleJobAtomically(job.getId(), "WORKER-3", "new-token", 180);
        assertThat(reclaimed).isEqualTo(0);

        int exhausted = jobRepository.exhaustStaleJobAtomically(job.getId());
        assertThat(exhausted).isEqualTo(1);

        DocumentProcessingJob updated = jobRepository.findById(job.getId()).orElseThrow();
        assertThat(updated.getStage()).isEqualTo(JobStage.FAILED);
        assertThat(updated.getClaimedBy()).isNull();
        assertThat(updated.getLeaseToken()).isNull();
        assertThat(updated.getLeaseExpiresAt()).isNull();
        assertThat(updated.getErrorMessage()).contains("Job retry limit exhausted");
    }
}
