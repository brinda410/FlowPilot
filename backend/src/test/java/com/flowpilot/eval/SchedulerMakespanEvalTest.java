package com.flowpilot.eval;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.flowpilot.dto.ExecutionResponse;
import com.flowpilot.dto.TaskDefinitionRequest;
import com.flowpilot.model.WorkflowStatus;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;
import com.flowpilot.service.TaskExecutionService;
import com.flowpilot.service.WorkflowExecutionHistoryService;
import com.flowpilot.service.WorkflowService;

import static com.flowpilot.eval.EvalSupport.unique;
import static com.flowpilot.eval.EvalSupport.workflow;

/**
 * Compares the dependency-driven scheduler against two reference points:
 *   critical path  - the theoretical minimum for any scheduler
 *   level barrier  - what the previous level-by-level scheduler needs
 *                    (sum over DAG levels of the slowest task in each level)
 */
@SpringBootTest(properties = "flowpilot.outbox.poll-interval-ms=3600000")
@Import(EvalSupport.Config.class)
class SchedulerMakespanEvalTest {

    private static final StringBuilder rows = new StringBuilder();

    @Autowired private WorkflowService workflowService;
    @Autowired private TaskExecutionService executionService;
    @Autowired private WorkflowExecutionHistoryService history;
    @Autowired private UserRepository users;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private WorkspaceMembershipRepository memberships;

    /** key -> (duration ms, dependencies) */
    private record Spec(String key, int ms, List<String> deps) {
    }

    private void evaluate(String name, List<Spec> specs) {
        evaluate(name, specs, true);
    }

    private void evaluate(String name, List<Spec> specs, boolean expectBigWin) {
        Map<String, Spec> byKey = new HashMap<>();
        specs.forEach(s -> byKey.put(s.key(), s));

        // Longest path ending at each task (critical path) and its level (unweighted depth).
        Map<String, Integer> finish = new HashMap<>();
        Map<String, Integer> level = new HashMap<>();
        for (Spec spec : specs) {            // specs are listed in topological order
            int start = 0;
            int depth = 0;
            for (String dep : spec.deps()) {
                start = Math.max(start, finish.get(dep));
                depth = Math.max(depth, level.get(dep) + 1);
            }
            finish.put(spec.key(), start + spec.ms());
            level.put(spec.key(), depth);
        }
        int criticalPath = finish.values().stream().max(Integer::compare).orElse(0);
        Map<Integer, Integer> slowestPerLevel = new HashMap<>();
        for (Spec spec : specs) {
            slowestPerLevel.merge(level.get(spec.key()), spec.ms(), Math::max);
        }
        int levelBarrier = slowestPerLevel.values().stream().mapToInt(Integer::intValue).sum();

        List<TaskDefinitionRequest> tasks = new ArrayList<>();
        for (Spec spec : specs) {
            tasks.add(EvalSupport.task(spec.key(), unique("SLEEP:" + spec.ms() + ":"), 0,
                    spec.deps().toArray(String[]::new)));
        }

        Long workspaceId = EvalSupport.createWorkspace(users, workspaces, memberships);
        Long workflowId = workflowService.createWorkflow(workflow(unique("mk-"), tasks), workspaceId).id();

        long start = System.nanoTime();
        executionService.executeWorkflow(workflowId, workspaceId);
        double measured = (System.nanoTime() - start) / 1e6;

        ExecutionResponse execution = history.getWorkflowExecutions(workflowId, workspaceId).get(0);
        assertEquals(WorkflowStatus.COMPLETED, execution.status());

        // Must beat the old level-by-level scheduler, and stay near the theoretical optimum.
        double allowed = expectBigWin ? levelBarrier * 0.9 : levelBarrier + 50;
        assertTrue(measured < allowed, name + ": " + measured + " ms vs barrier " + levelBarrier);
        assertTrue(measured < criticalPath + 250, name + ": " + measured + " ms vs critical path " + criticalPath);

        rows.append(String.format("| %s | %d | %,d ms | %,d ms | **%,.0f ms** | %.0f%% faster |%n",
                name, specs.size(), criticalPath, levelBarrier, measured,
                100.0 * (levelBarrier - measured) / levelBarrier));
    }

    @Test
    void unevenBranches() {
        executionService.hashCode();        // context warm-up happens in the first test
        evaluate("Two uneven branches (slow then fast, fast then slow)", List.of(
                new Spec("a", 400, List.of()),
                new Spec("c", 50, List.of()),
                new Spec("b", 50, List.of("a")),
                new Spec("d", 400, List.of("c"))));
    }

    @Test
    void longChainBesideSlowTask() {
        evaluate("4-step chain beside one slow task, then a join", List.of(
                new Spec("x1", 100, List.of()),
                new Spec("y", 400, List.of()),
                new Spec("x2", 100, List.of("x1")),
                new Spec("x3", 100, List.of("x2")),
                new Spec("x4", 100, List.of("x3")),
                new Spec("z", 50, List.of("x4", "y"))));
    }

    @Test
    void randomDag() {
        Random random = new Random(7);
        List<Spec> specs = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            List<String> deps = new ArrayList<>();
            for (int j = Math.max(0, i - 10); j < i; j++) {
                if (random.nextDouble() < 0.12) {
                    deps.add("t" + j);
                }
            }
            specs.add(new Spec("t" + i, 20 + random.nextInt(181), deps));
        }
        evaluate("Random 40-task DAG (20-200 ms tasks, seed 7)", specs, false);
    }

    @AfterAll
    static void writeReport() {
        EvalReport.write("scheduler-makespan", """
                | Workflow shape | Tasks | Critical path (theoretical best) | Old level-by-level scheduler | Dependency-driven scheduler | vs old |
                |---|---:|---:|---:|---:|---:|
                """ + rows);
    }
}
