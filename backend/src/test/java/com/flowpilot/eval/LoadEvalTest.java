package com.flowpilot.eval;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.flowpilot.dto.ExecutionResponse;
import com.flowpilot.model.WorkflowStatus;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;
import com.flowpilot.service.OutboxPublisherService;
import com.flowpilot.service.WorkflowExecutionConsumer;
import com.flowpilot.service.WorkflowExecutionHistoryService;
import com.flowpilot.service.WorkflowExecutionPersistenceService;
import com.flowpilot.service.WorkflowService;

import static com.flowpilot.eval.EvalSupport.task;
import static com.flowpilot.eval.EvalSupport.unique;
import static com.flowpilot.eval.EvalSupport.workflow;

/**
 * Load test through the full asynchronous path:
 *   concurrent clients -> enqueue (execution + outbox row in one transaction)
 *   -> outbox publisher -> "Kafka" (every message delivered TWICE)
 *   -> consumer pool -> DAG engine -> database.
 * Checks that every workflow finishes and every task runs exactly once.
 */
@SpringBootTest(properties = {
        "flowpilot.outbox.poll-interval-ms=3600000",
        "logging.level.com.flowpilot=WARN"
})
@Import(EvalSupport.Config.class)
class LoadEvalTest {

    private static final int CLIENTS = 20;
    private static final int WORKFLOWS_PER_CLIENT = 10;
    private static final int CONSUMERS = 4;

    @MockitoBean private KafkaTemplate<String, String> kafka;

    @Autowired private WorkflowService workflowService;
    @Autowired private WorkflowExecutionPersistenceService persistence;
    @Autowired private OutboxPublisherService publisher;
    @Autowired private WorkflowExecutionConsumer consumer;
    @Autowired private WorkflowExecutionHistoryService history;
    @Autowired private EvalTaskExecutor executor;
    @Autowired private UserRepository users;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private WorkspaceMembershipRepository memberships;

    private record Submitted(Long workflowId, Long workspaceId, List<String> taskNames, LocalDateTime at) {
    }

    @Test
    void twoHundredWorkflowsFromTwentyClients() throws Exception {
        ExecutorService consumers = Executors.newFixedThreadPool(CONSUMERS);
        when(kafka.send(anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            String payload = invocation.getArgument(2);
            // At-least-once delivery: every message arrives twice.
            consumers.submit(() -> consumer.consume(payload));
            consumers.submit(() -> consumer.consume(payload));
            return CompletableFuture.completedFuture(null);
        });

        // Each client gets its own workspace and pre-created workflows.
        List<List<Submitted>> perClient = new ArrayList<>();
        for (int c = 0; c < CLIENTS; c++) {
            Long workspaceId = EvalSupport.createWorkspace(users, workspaces, memberships);
            List<Submitted> mine = new ArrayList<>();
            for (int w = 0; w < WORKFLOWS_PER_CLIENT; w++) {
                List<String> names = List.of(unique("e-"), unique("c-"), unique("n-"), unique("l-"));
                Long workflowId = workflowService.createWorkflow(workflow(unique("load-"), List.of(
                        task("extract", names.get(0), 0),
                        task("clean", names.get(1), 0, "extract"),
                        task("enrich", names.get(2), 0, "extract"),
                        task("load", names.get(3), 0, "clean", "enrich"))), workspaceId).id();
                mine.add(new Submitted(workflowId, workspaceId, names, null));
            }
            perClient.add(mine);
        }

        // Publisher runs continuously, like the @Scheduled job in production.
        AtomicBoolean publishing = new AtomicBoolean(true);
        Thread relay = new Thread(() -> {
            while (publishing.get()) {
                publisher.publishPendingEvents();
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
        relay.start();

        // 20 clients submit at the same moment.
        Map<Long, LocalDateTime> submittedAt = new ConcurrentHashMap<>();
        ExecutorService clients = Executors.newFixedThreadPool(CLIENTS);
        CountDownLatch go = new CountDownLatch(1);
        long startNanos = System.nanoTime();
        LocalDateTime startClock = LocalDateTime.now();
        for (List<Submitted> mine : perClient) {
            clients.submit(() -> {
                go.await();
                for (Submitted s : mine) {
                    submittedAt.put(s.workflowId(), LocalDateTime.now());
                    persistence.enqueue(s.workflowId(), s.workspaceId());
                }
                return null;
            });
        }
        go.countDown();
        clients.shutdown();
        assertTrue(clients.awaitTermination(60, TimeUnit.SECONDS));

        // Wait for every execution to finish.
        List<Submitted> all = perClient.stream().flatMap(List::stream).toList();
        long deadline = System.currentTimeMillis() + 120_000;
        List<ExecutionResponse> done = new ArrayList<>();
        while (System.currentTimeMillis() < deadline) {
            done.clear();
            for (Submitted s : all) {
                List<ExecutionResponse> runs = history.getWorkflowExecutions(s.workflowId(), s.workspaceId());
                if (runs.size() == 1 && runs.get(0).status() == WorkflowStatus.COMPLETED) {
                    done.add(runs.get(0));
                }
            }
            if (done.size() == all.size()) {
                break;
            }
            Thread.sleep(100);
        }
        double wallSeconds = (System.nanoTime() - startNanos) / 1e9;
        publishing.set(false);
        relay.join();
        consumers.shutdown();
        consumers.awaitTermination(30, TimeUnit.SECONDS);

        assertEquals(all.size(), done.size(), "every workflow completed");

        int duplicates = 0;
        for (Submitted s : all) {
            for (String name : s.taskNames()) {
                if (executor.callsFor(name) != 1) {
                    duplicates++;
                }
            }
        }
        assertEquals(0, duplicates, "every task ran exactly once despite double delivery");

        double[] latencies = new double[done.size()];
        LocalDateTime lastFinish = startClock;
        for (int i = 0; i < done.size(); i++) {
            ExecutionResponse run = done.get(i);
            LocalDateTime submitted = submittedAt.get(run.workflowId());
            latencies[i] = Duration.between(submitted, run.completedAt()).toMillis();
            if (run.completedAt().isAfter(lastFinish)) {
                lastFinish = run.completedAt();
            }
        }
        double busySeconds = Duration.between(startClock, lastFinish).toMillis() / 1000.0;

        EvalReport.write("load-test", String.format("""
                | Metric | Value |
                |---|---:|
                | Workflows submitted | %d (%d concurrent clients x %d) |
                | Tasks executed | %d |
                | Kafka deliveries | %d (every message delivered twice) |
                | Workflows completed | **%d / %d** |
                | Tasks run more than once | **%d** |
                | Throughput (submit to last completion) | %.0f workflows/s (%.0f tasks/s) |
                | End-to-end latency p50 (submit to COMPLETED) | %s |
                | End-to-end latency p95 | %s |
                | End-to-end latency max | %s |

                **Bug this eval found:** the first run reported 228 tasks executed twice.
                Two concurrent deliveries of the same message both read the execution as
                QUEUED before either saved RUNNING (check-then-act race). The fix is an
                atomic `UPDATE ... SET status = RUNNING WHERE id = ? AND status = QUEUED`
                in `WorkflowExecutionRepository.claimQueued`; only the delivery that
                updates one row runs the plan. After the fix: 0 duplicates.
                """,
                all.size(), CLIENTS, WORKFLOWS_PER_CLIENT,
                all.size() * 4,
                all.size() * 2,
                done.size(), all.size(),
                duplicates,
                all.size() / busySeconds, all.size() * 4 / busySeconds,
                EvalReport.ms(EvalReport.percentile(latencies, 50)),
                EvalReport.ms(EvalReport.percentile(latencies, 95)),
                EvalReport.ms(EvalReport.percentile(latencies, 100))));

        assertTrue(wallSeconds < 120);
    }
}
