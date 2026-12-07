package com.flowpilot.eval;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.flowpilot.dto.ExecutionResponse;
import com.flowpilot.model.OutboxEvent;
import com.flowpilot.model.WorkflowStatus;
import com.flowpilot.repository.OutboxEventRepository;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;
import com.flowpilot.service.OutboxClaimService;
import com.flowpilot.service.OutboxPublisherService;
import com.flowpilot.service.WorkflowExecutionConsumer;
import com.flowpilot.service.WorkflowExecutionHistoryService;
import com.flowpilot.service.WorkflowExecutionPersistenceService;
import com.flowpilot.service.WorkflowService;

import static com.flowpilot.eval.EvalSupport.task;
import static com.flowpilot.eval.EvalSupport.unique;
import static com.flowpilot.eval.EvalSupport.workflow;

/**
 * Evaluates the transactional outbox and the Kafka consumer under failure:
 * broker outages, publisher crashes, competing publishers and duplicate
 * delivery. Kafka is replaced by a controllable mock; everything else
 * (services, transactions, database) is real.
 */
@SpringBootTest(properties = {
        "flowpilot.outbox.poll-interval-ms=3600000",
        // The outage scenarios fail hundreds of sends on purpose.
        "logging.level.com.flowpilot.service.OutboxPublisherService=OFF"
})
@Import(EvalSupport.Config.class)
class OutboxReliabilityEvalTest {

    private static final StringBuilder report = new StringBuilder();

    @MockitoBean private KafkaTemplate<String, String> kafka;

    @Autowired private OutboxPublisherService publisher;
    @Autowired private OutboxClaimService claimService;
    @Autowired private OutboxEventRepository outbox;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private WorkflowService workflowService;
    @Autowired private WorkflowExecutionPersistenceService persistence;
    @Autowired private WorkflowExecutionConsumer consumer;
    @Autowired private WorkflowExecutionHistoryService history;
    @Autowired private EvalTaskExecutor executor;
    @Autowired private UserRepository users;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private WorkspaceMembershipRepository memberships;

    private final AtomicBoolean brokerUp = new AtomicBoolean(true);
    private final Map<String, AtomicInteger> delivered = new ConcurrentHashMap<>();
    private final AtomicInteger sendAttempts = new AtomicInteger();

    @BeforeEach
    void setUp() {
        outbox.deleteAll();
        delivered.clear();
        sendAttempts.set(0);
        brokerUp.set(true);

        when(kafka.send(anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            sendAttempts.incrementAndGet();
            if (!brokerUp.get()) {
                return CompletableFuture.failedFuture(new RuntimeException("broker unavailable"));
            }
            delivered.computeIfAbsent(invocation.getArgument(1), key -> new AtomicInteger()).incrementAndGet();
            return CompletableFuture.completedFuture(null);
        });
    }

    private List<String> seedEvents(int count) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String aggregateId = unique("exec-");
            outbox.save(new OutboxEvent("WORKFLOW_EXECUTION", aggregateId, "WORKFLOW_EXECUTION_REQUESTED", "{}"));
            ids.add(aggregateId);
        }
        return ids;
    }

    /** Runs the scheduled publisher until it finds nothing more to claim. */
    private int drain() {
        int rounds = 0;
        long before;
        do {
            before = sendAttempts.get();
            publisher.publishPendingEvents();
            rounds++;
        } while (sendAttempts.get() > before && rounds < 100);
        return rounds;
    }

    private void timePasses() {
        jdbc.update("UPDATE outbox_events SET next_attempt_at = ?", LocalDateTime.now().minusSeconds(1));
    }

    private long countByStatus(String status) {
        return outbox.findAll().stream().filter(e -> status.equals(e.getStatus())).count();
    }

    @Test
    void brokerOutageLosesNothingAndDuplicatesNothing() {
        int events = 200;
        List<String> ids = seedEvents(events);

        // Kafka is down for three publish cycles.
        brokerUp.set(false);
        for (int outageRound = 0; outageRound < 3; outageRound++) {
            drain();
            assertEquals(events, countByStatus("PENDING"), "events must stay queued during the outage");
            timePasses();
        }
        int failedAttempts = sendAttempts.get();

        // Kafka recovers.
        brokerUp.set(true);
        drain();

        assertEquals(events, countByStatus("PUBLISHED"));
        assertEquals(Set.copyOf(ids), delivered.keySet(), "every event delivered");
        assertTrue(delivered.values().stream().allMatch(c -> c.get() == 1), "no event delivered twice");
        assertTrue(outbox.findAll().stream().allMatch(e -> e.getAttemptCount() == 3));

        report.append(String.format(
                "| Kafka down for 3 publish cycles, then recovers | %d events | %d failed sends retried; **%d/%d delivered, 0 lost, 0 duplicates** |%n",
                events, failedAttempts, delivered.size(), events));
    }

    @Test
    void crashedPublisherLeaseExpiresAndEventsAreRecovered() {
        int events = 20;
        seedEvents(events);

        // A publisher claims the batch and then dies before sending anything.
        List<OutboxEvent> claimed = claimService.claimEvents();
        assertEquals(events, claimed.size());

        // While the 60 s lease is active nobody else may take them.
        drain();
        assertEquals(0, delivered.size(), "leased events must not be double-published");

        // Lease expires -> another publisher recovers them.
        jdbc.update("UPDATE outbox_events SET locked_until = ?", LocalDateTime.now().minusSeconds(1));
        drain();

        assertEquals(events, delivered.size());
        assertEquals(events, countByStatus("PUBLISHED"));

        report.append(String.format(
                "| Publisher crashes after claiming a batch | %d events | Untouched while the 60 s lease holds, then recovered: **%d/%d delivered** |%n",
                events, delivered.size(), events));
    }

    @Test
    void competingPublishersNeverClaimTheSameEvent() throws Exception {
        int events = 300;
        int publishers = 4;
        seedEvents(events);

        Set<UUID> claimed = Collections.newSetFromMap(new ConcurrentHashMap<>());
        AtomicInteger duplicates = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(publishers);
        CountDownLatch start = new CountDownLatch(1);

        for (int p = 0; p < publishers; p++) {
            pool.submit(() -> {
                start.await();
                List<OutboxEvent> batch;
                do {
                    batch = claimService.claimEvents();
                    for (OutboxEvent event : batch) {
                        if (!claimed.add(event.getId())) {
                            duplicates.incrementAndGet();
                        }
                    }
                } while (!batch.isEmpty());
                return null;
            });
        }

        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS));

        assertEquals(0, duplicates.get());
        assertEquals(events, claimed.size());

        report.append(String.format(
                "| %d publishers claim concurrently (row locks) | %d events | **%d claimed once each, 0 claimed twice** |%n",
                publishers, events, claimed.size()));
    }

    @Test
    void permanentlyFailingEventIsParkedAfterTenAttempts() {
        seedEvents(1);
        brokerUp.set(false);

        for (int attempt = 0; attempt < 12; attempt++) {
            drain();
            timePasses();
        }

        OutboxEvent event = outbox.findAll().get(0);
        assertEquals("FAILED", event.getStatus());
        assertEquals(10, event.getAttemptCount());
        assertEquals(10, sendAttempts.get(), "no sends after the event is parked");

        report.append("| Kafka rejects one event forever | 1 event | Retried 10 times with backoff, then parked as FAILED (no endless retry loop) |\n");
    }

    @Test
    void duplicateKafkaDeliveryExecutesTheWorkflowOnce() {
        Long workspaceId = EvalSupport.createWorkspace(users, workspaces, memberships);
        List<String> names = List.of(unique("a-"), unique("b-"), unique("c-"));
        Long workflowId = workflowService.createWorkflow(workflow(unique("dup-"), List.of(
                task("a", names.get(0), 0),
                task("b", names.get(1), 0, "a"),
                task("c", names.get(2), 0, "a"))), workspaceId).id();

        // Enqueue writes the execution row and the outbox event in one transaction.
        persistence.enqueue(workflowId, workspaceId);
        OutboxEvent event = outbox.findAll().stream()
                .filter(e -> e.getPayload().contains("\"workflowId\":" + workflowId))
                .findFirst().orElseThrow();

        // Kafka is at-least-once: deliver the same message three times.
        for (int i = 0; i < 3; i++) {
            consumer.consume(event.getPayload());
        }

        List<ExecutionResponse> executions = history.getWorkflowExecutions(workflowId, workspaceId);
        assertEquals(1, executions.size());
        assertEquals(WorkflowStatus.COMPLETED, executions.get(0).status());
        for (String name : names) {
            assertEquals(1, executor.callsFor(name), "task ran more than once: " + name);
        }

        report.append("| Same Kafka message delivered 3 times | 1 workflow, 3 tasks | Executed **once**: each task invoked exactly 1 time |\n");
    }

    @Test
    void backoffScheduleIsExponentialAndCapped() {
        OutboxEvent event = new OutboxEvent("T", "id", "E", "{}");
        List<Long> delays = new ArrayList<>();

        for (int attempt = 1; attempt <= 9; attempt++) {
            LocalDateTime before = LocalDateTime.now();
            event.markFailed("boom");
            delays.add(Math.round(java.time.Duration.between(before, event.getNextAttemptAt()).toMillis() / 1000.0));
        }

        assertEquals(List.of(4L, 8L, 16L, 32L, 64L, 128L, 256L, 256L, 256L), delays);
        event.markFailed("boom");
        assertEquals("FAILED", event.getStatus());

        report.append("| Retry delays after each failure | 1 event | " + delays.toString().replace("[", "").replace("]", "")
                .replace(", ", " s, ") + " s, then parked |\n");
    }

    @AfterAll
    static void writeReport() {
        EvalReport.write("outbox-reliability", """
                | Failure scenario | Load | Result |
                |---|---|---|
                """ + report);
    }
}
