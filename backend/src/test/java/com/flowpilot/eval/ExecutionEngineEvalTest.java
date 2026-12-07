package com.flowpilot.eval;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.flowpilot.dto.ExecutionResponse;
import com.flowpilot.dto.ExecutionResponse.TaskExecutionResponse;
import com.flowpilot.dto.TaskDefinitionRequest;
import com.flowpilot.model.WorkflowStatus;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;
import com.flowpilot.service.TaskExecutionService;
import com.flowpilot.service.WorkflowExecutionHistoryService;
import com.flowpilot.service.WorkflowService;

import static com.flowpilot.eval.EvalSupport.task;
import static com.flowpilot.eval.EvalSupport.unique;
import static com.flowpilot.eval.EvalSupport.workflow;

/**
 * Evaluates the execution engine end to end (service layer + H2 database):
 * failure semantics, retries, parallel speed-up and per-workflow overhead.
 */
@SpringBootTest(properties = "flowpilot.outbox.poll-interval-ms=3600000")
@Import(EvalSupport.Config.class)
class ExecutionEngineEvalTest {

    private static final StringBuilder semantics = new StringBuilder();

    @Autowired private WorkflowService workflowService;
    @Autowired private TaskExecutionService executionService;
    @Autowired private WorkflowExecutionHistoryService historyService;
    @Autowired private EvalTaskExecutor executor;
    @Autowired private UserRepository users;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private WorkspaceMembershipRepository memberships;

    private ExecutionResponse run(List<TaskDefinitionRequest> tasks) {
        Long workspaceId = EvalSupport.createWorkspace(users, workspaces, memberships);
        Long workflowId = workflowService.createWorkflow(workflow(unique("wf-"), tasks), workspaceId).id();

        executionService.executeWorkflow(workflowId, workspaceId);

        List<ExecutionResponse> executions = historyService.getWorkflowExecutions(workflowId, workspaceId);
        assertEquals(1, executions.size());
        return executions.get(0);
    }

    private static Map<String, TaskExecutionResponse> byKey(ExecutionResponse execution) {
        return execution.tasks().stream().collect(Collectors.toMap(TaskExecutionResponse::taskKey, t -> t));
    }

    @Test
    void transientFailuresRecoverWithinTheRetryBudget() {
        String flaky = unique("FLAKY:2:");
        ExecutionResponse execution = run(List.of(task("a", flaky, 2)));
        TaskExecutionResponse a = byKey(execution).get("a");

        assertEquals(WorkflowStatus.COMPLETED, execution.status());
        assertEquals("COMPLETED", a.status());
        assertEquals(2, a.retryCount());
        assertEquals(3, executor.callsFor(flaky));

        semantics.append("| Task fails twice, `maxRetries = 2` | Succeeds on attempt 3, workflow COMPLETED, retryCount = 2 | Pass |\n");
    }

    @Test
    void retriesAreBoundedWhenFailuresExceedTheBudget() {
        String flaky = unique("FLAKY:3:");
        ExecutionResponse execution = run(List.of(task("a", flaky, 2)));

        assertEquals(WorkflowStatus.FAILED, execution.status());
        assertEquals("FAILED", byKey(execution).get("a").status());
        assertEquals(3, executor.callsFor(flaky), "exactly maxRetries + 1 attempts");

        semantics.append("| Task fails 3 times, `maxRetries = 2` | Stops after exactly 3 attempts, workflow FAILED | Pass |\n");
    }

    @Test
    void failureSkipsDownstreamButFinishesTheCurrentLevel() {
        String fail = unique("FAIL:");
        String sibling = unique("sibling-");
        String downstream = unique("downstream-");

        // a -> {b (fails), d}, b -> c
        ExecutionResponse execution = run(List.of(
                task("a", unique("root-"), 0),
                task("b", fail, 1, "a"),
                task("d", sibling, 0, "a"),
                task("c", downstream, 0, "b")));

        Map<String, TaskExecutionResponse> tasks = byKey(execution);

        assertEquals(WorkflowStatus.FAILED, execution.status());
        assertEquals("COMPLETED", tasks.get("a").status());
        assertEquals("FAILED", tasks.get("b").status());
        assertEquals("COMPLETED", tasks.get("d").status());
        assertEquals("SKIPPED", tasks.get("c").status());
        assertEquals(0, executor.callsFor(downstream), "downstream task must never run");
        assertTrue(execution.errorMessage() != null && !execution.errorMessage().isBlank());

        semantics.append("| Middle task fails permanently | Upstream COMPLETED, parallel sibling COMPLETED, failed task FAILED, downstream SKIPPED and never invoked, error recorded | Pass |\n");
    }

    @Test
    void independentTasksRunInParallel() {
        int sleepMs = 200;
        StringBuilder rows = new StringBuilder();
        double speedupAt8 = 0;

        run(List.of(task("warmup", unique("SLEEP:10:"), 0)));   // JIT + pool warm-up

        for (int width : new int[] {1, 2, 4, 8, 16}) {
            List<TaskDefinitionRequest> tasks = new ArrayList<>();
            for (int i = 0; i < width; i++) {
                tasks.add(task("t" + i, unique("SLEEP:" + sleepMs + ":"), 0));
            }

            long start = System.nanoTime();
            ExecutionResponse execution = run(tasks);
            double wallMs = (System.nanoTime() - start) / 1e6;

            assertEquals(WorkflowStatus.COMPLETED, execution.status());

            double sequentialMs = (double) width * sleepMs;
            double speedup = sequentialMs / wallMs;
            if (width == 8) {
                speedupAt8 = speedup;
            }

            rows.append(String.format("| %d | %,.0f ms | %,.0f ms | %.1fx |%n", width, sequentialMs, wallMs, speedup));
        }

        EvalReport.write("parallelism", """
                | Independent tasks (200 ms each) | If run one by one | FlowPilot wall time | Speed-up |
                |---:|---:|---:|---:|
                """ + rows);

        assertTrue(speedupAt8 > 5.0, "8 independent tasks should run mostly in parallel, got " + speedupAt8);
    }

    @Test
    void perWorkflowOverhead() {
        int workflows = 60;
        double[] times = new double[workflows];

        for (int i = 0; i < workflows + 10; i++) {
            List<TaskDefinitionRequest> diamond = List.of(
                    task("extract", unique("extract-"), 0),
                    task("clean", unique("clean-"), 0, "extract"),
                    task("enrich", unique("enrich-"), 0, "extract"),
                    task("load", unique("load-"), 0, "clean", "enrich"));

            long start = System.nanoTime();
            ExecutionResponse execution = run(diamond);
            double ms = (System.nanoTime() - start) / 1e6;

            assertEquals(WorkflowStatus.COMPLETED, execution.status());
            if (i >= 10) {           // first 10 are JIT warm-up
                times[i - 10] = ms;
            }
        }

        double total = 0;
        for (double t : times) {
            total += t;
        }

        EvalReport.write("overhead", String.format("""
                | Metric (4-task diamond, zero-work tasks, %d runs) | Value |
                |---|---:|
                | End-to-end latency p50 (create + plan + execute + persist + read history) | %s |
                | End-to-end latency p95 | %s |
                | Sequential throughput, one client | %.0f workflows/s (%.0f tasks/s) |
                """,
                workflows,
                EvalReport.ms(EvalReport.percentile(times, 50)),
                EvalReport.ms(EvalReport.percentile(times, 95)),
                workflows / (total / 1000),
                4 * workflows / (total / 1000)));
    }

    @AfterAll
    static void writeReport() {
        EvalReport.write("failure-semantics", """
                | Scenario | Expected behaviour | Result |
                |---|---|---|
                """ + semantics);
    }
}
