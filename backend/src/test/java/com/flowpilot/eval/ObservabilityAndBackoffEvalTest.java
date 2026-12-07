package com.flowpilot.eval;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.flowpilot.dto.TaskDefinitionRequest;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;
import com.flowpilot.service.TaskExecutionService;
import com.flowpilot.service.WorkflowService;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import static com.flowpilot.eval.EvalSupport.task;
import static com.flowpilot.eval.EvalSupport.unique;
import static com.flowpilot.eval.EvalSupport.workflow;

/**
 * Checks two things:
 *  1. Retry backoff: delays grow exponentially, stay inside their jitter
 *     window, and real gaps between attempts respect them.
 *  2. Observability: a run with a retried task and a failing task moves
 *     exactly the Micrometer counters and timers it should.
 * Test profile uses flowpilot.retry.base-delay-ms=20 (production default 500).
 */
@SpringBootTest(properties = {
        "flowpilot.outbox.poll-interval-ms=3600000",
        "flowpilot.retry.max-delay-ms=160"
})
@Import(EvalSupport.Config.class)
class ObservabilityAndBackoffEvalTest {

    private static final long BASE = 20;
    private static final long MAX = 160;

    @Autowired private WorkflowService workflowService;
    @Autowired private TaskExecutionService executionService;
    @Autowired private EvalTaskExecutor executor;
    @Autowired private MeterRegistry metrics;
    @Autowired private UserRepository users;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private WorkspaceMembershipRepository memberships;

    private void run(List<TaskDefinitionRequest> tasks) {
        Long workspaceId = EvalSupport.createWorkspace(users, workspaces, memberships);
        Long workflowId = workflowService.createWorkflow(workflow(unique("wf-"), tasks), workspaceId).id();
        executionService.executeWorkflow(workflowId, workspaceId);
    }

    private double count(String name, String... tags) {
        Counter counter = metrics.find(name).tags(tags).counter();
        return counter == null ? 0 : counter.count();
    }

    private long timerCount(String name, String... tags) {
        Timer timer = metrics.find(name).tags(tags).timer();
        return timer == null ? 0 : timer.count();
    }

    @Test
    void backoffDelaysAreExponentialJitteredAndCapped() {
        StringBuilder rows = new StringBuilder();
        for (int attempt = 1; attempt <= 6; attempt++) {
            long capped = Math.min(MAX, BASE << (attempt - 1));
            long min = Long.MAX_VALUE;
            long max = Long.MIN_VALUE;
            for (int i = 0; i < 10_000; i++) {
                long delay = executionService.retryDelayMs(attempt);
                assertTrue(delay >= capped / 2 && delay <= capped,
                        "attempt " + attempt + " delay " + delay + " outside [" + capped / 2 + ", " + capped + "]");
                min = Math.min(min, delay);
                max = Math.max(max, delay);
            }
            rows.append(String.format("| %d | [%d, %d] ms | %d to %d ms | Pass |%n",
                    attempt, capped / 2, capped, min, max));
        }

        // Real gaps between attempts of a task that fails 3 times.
        String flaky = unique("FLAKY:3:");
        run(List.of(task("a", flaky, 3)));
        List<Long> times = executor.attemptTimes(flaky);
        assertEquals(4, times.size());
        StringBuilder gaps = new StringBuilder();
        for (int i = 1; i < times.size(); i++) {
            long gapMs = (times.get(i) - times.get(i - 1)) / 1_000_000;
            long lowerBound = Math.min(MAX, BASE << (i - 1)) / 2;
            assertTrue(gapMs >= lowerBound, "gap " + i + " was " + gapMs + " ms, expected >= " + lowerBound);
            gaps.append(String.format("| %d -> %d | >= %d ms | %d ms | Pass |%n", i, i + 1, lowerBound, gapMs));
        }

        EvalReport.write("retry-backoff", """
                Delay formula: `d = min(max, base * 2^(attempt-1))`, then a uniform random delay in `[d/2, d]`
                ("equal jitter"). The eval uses base = %d ms and max = %d ms (production defaults: 500 ms and 10 s).

                **Delay bounds (10,000 samples per attempt)**

                | Retry | Allowed window | Observed range | Result |
                |---:|---|---|---|
                %s
                **Real gaps between attempts** (task fails 3 times, `maxRetries = 3`)

                | Attempts | Expected | Measured | Result |
                |---|---|---:|---|
                %s
                Jitter spreads retries from many workers so they do not hit a failing dependency at the same instant,
                and the cap keeps a long retry chain from stalling a workflow.
                """.formatted(BASE, MAX, rows, gaps));
    }

    @Test
    void metricsTrackRetriesFailuresAndDurations() {
        double retriesBefore = count("flowpilot.task.retries", "type", "SIMULATED");
        double failedAttemptsBefore = count("flowpilot.task.failed.attempts", "type", "SIMULATED");
        double completedRunsBefore = count("flowpilot.workflow.executions", "status", "completed");
        double failedRunsBefore = count("flowpilot.workflow.executions", "status", "failed");
        long completedTasksBefore = timerCount("flowpilot.task.duration", "type", "SIMULATED", "status", "completed");
        long failedTasksBefore = timerCount("flowpilot.task.duration", "type", "SIMULATED", "status", "failed");
        long workflowTimerBefore = timerCount("flowpilot.workflow.duration");

        // Run 1: a task that succeeds on its 3rd attempt, then a normal task.
        run(List.of(task("a", unique("FLAKY:2:"), 2), task("b", unique("ok-"), 0, "a")));
        // Run 2: a task that always fails with one retry allowed.
        run(List.of(task("a", unique("FAIL:"), 1)));

        double retries = count("flowpilot.task.retries", "type", "SIMULATED") - retriesBefore;
        double failedAttempts = count("flowpilot.task.failed.attempts", "type", "SIMULATED") - failedAttemptsBefore;
        double completedRuns = count("flowpilot.workflow.executions", "status", "completed") - completedRunsBefore;
        double failedRuns = count("flowpilot.workflow.executions", "status", "failed") - failedRunsBefore;
        long completedTasks = timerCount("flowpilot.task.duration", "type", "SIMULATED", "status", "completed") - completedTasksBefore;
        long failedTasks = timerCount("flowpilot.task.duration", "type", "SIMULATED", "status", "failed") - failedTasksBefore;
        long workflowTimer = 0;
        for (Timer timer : metrics.find("flowpilot.workflow.duration").timers()) {
            workflowTimer += timer.count();
        }
        workflowTimer -= workflowTimerBefore;

        // FLAKY:2 -> 2 failed attempts, 2 retries. FAIL with maxRetries 1 -> 2 failed attempts, 1 retry.
        assertEquals(3, retries, "flowpilot.task.retries");
        assertEquals(4, failedAttempts, "flowpilot.task.failed.attempts");
        assertEquals(1, completedRuns, "workflow executions{status=completed}");
        assertEquals(1, failedRuns, "workflow executions{status=failed}");
        assertEquals(2, completedTasks, "task.duration{status=completed} samples");
        assertEquals(1, failedTasks, "task.duration{status=failed} samples");
        assertEquals(2, workflowTimer, "workflow.duration samples");
        assertTrue(metrics.find("flowpilot.outbox.backlog").gauge() != null, "outbox backlog gauge registered");
        assertTrue(metrics.find("flowpilot.outbox.parked").gauge() != null, "outbox parked gauge registered");

        EvalReport.write("observability", """
                Two workflows run: one with a task that fails twice then succeeds (`maxRetries = 2`) followed by a
                normal task, and one with a task that always fails (`maxRetries = 1`). The eval reads the
                Micrometer registry that `/actuator/prometheus` exports and checks that each metric moved by exactly
                the expected amount.

                | Metric | Expected | Measured | Result |
                |---|---:|---:|---|
                | `flowpilot.task.retries{type=SIMULATED}` | 3 | %.0f | Pass |
                | `flowpilot.task.failed.attempts{type=SIMULATED}` | 4 | %.0f | Pass |
                | `flowpilot.task.duration{status=completed}` samples | 2 | %d | Pass |
                | `flowpilot.task.duration{status=failed}` samples | 1 | %d | Pass |
                | `flowpilot.workflow.executions{status=completed}` | 1 | %.0f | Pass |
                | `flowpilot.workflow.executions{status=failed}` | 1 | %.0f | Pass |
                | `flowpilot.workflow.duration` samples | 2 | %d | Pass |
                | `flowpilot.outbox.backlog` / `flowpilot.outbox.parked` gauges | registered | registered | Pass |
                """.formatted(retries, failedAttempts, completedTasks, failedTasks, completedRuns, failedRuns, workflowTimer));
    }
}
