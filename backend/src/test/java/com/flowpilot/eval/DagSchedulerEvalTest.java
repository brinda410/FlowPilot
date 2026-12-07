package com.flowpilot.eval;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import com.flowpilot.model.WorkflowTask;
import com.flowpilot.service.DagExecutionService;

/**
 * Property-based evaluation of the DAG scheduler on thousands of random
 * graphs (fixed seed, so results are reproducible).
 */
class DagSchedulerEvalTest {

    private static final long SEED = 20261207L;
    private static final DagExecutionService dag = new DagExecutionService();
    private static final StringBuilder report = new StringBuilder();

    /** Random DAG: edges only go from earlier to later tasks, then the list is shuffled. */
    private static List<WorkflowTask> randomDag(Random random, int size, double edgeProbability) {
        List<WorkflowTask> tasks = new ArrayList<>();

        for (int i = 0; i < size; i++) {
            tasks.add(new WorkflowTask("t" + i, "Task " + i, "", i));
        }

        for (int j = 1; j < size; j++) {
            for (int i = Math.max(0, j - 40); i < j; i++) {
                if (random.nextDouble() < edgeProbability) {
                    tasks.get(j).getDependencies().add(tasks.get(i));
                }
            }
        }

        List<WorkflowTask> shuffled = new ArrayList<>(tasks);
        java.util.Collections.shuffle(shuffled, random);
        return shuffled;
    }

    /** Longest dependency chain, i.e. the minimum possible number of levels. */
    private static int criticalPathLength(List<WorkflowTask> tasks) {
        Map<WorkflowTask, Integer> depth = new HashMap<>();
        int longest = 0;

        for (WorkflowTask task : tasks) {
            longest = Math.max(longest, depth(task, depth));
        }

        return longest;
    }

    private static int depth(WorkflowTask task, Map<WorkflowTask, Integer> memo) {
        Integer known = memo.get(task);
        if (known != null) {
            return known;
        }

        int best = 0;
        for (WorkflowTask dependency : task.getDependencies()) {
            best = Math.max(best, depth(dependency, memo));
        }

        memo.put(task, best + 1);
        return best + 1;
    }

    @Test
    void levelsAreValidAndMinimalOnRandomDags() {
        Random random = new Random(SEED);
        int graphs = 2_000;
        int totalTasks = 0;
        int totalEdges = 0;
        int optimal = 0;

        for (int g = 0; g < graphs; g++) {
            int size = 1 + random.nextInt(300);
            List<WorkflowTask> tasks = randomDag(random, size, random.nextDouble() * 0.15);

            List<List<WorkflowTask>> levels = dag.resolveExecutionLevels(tasks);

            Map<WorkflowTask, Integer> levelOf = new HashMap<>();
            for (int l = 0; l < levels.size(); l++) {
                for (WorkflowTask task : levels.get(l)) {
                    assertTrue(levelOf.put(task, l) == null, "task scheduled twice");
                }
            }

            // 1. Every task is scheduled exactly once.
            assertEquals(new HashSet<>(tasks), levelOf.keySet());

            // 2. Every dependency runs in a strictly earlier level.
            for (WorkflowTask task : tasks) {
                for (WorkflowTask dependency : task.getDependencies()) {
                    assertTrue(levelOf.get(dependency) < levelOf.get(task), "dependency order violated");
                    totalEdges++;
                }
            }

            // 3. Tasks in the same level never depend on each other (safe to run in parallel).
            for (List<WorkflowTask> level : levels) {
                Set<WorkflowTask> sameLevel = new HashSet<>(level);
                for (WorkflowTask task : level) {
                    for (WorkflowTask dependency : task.getDependencies()) {
                        assertTrue(!sameLevel.contains(dependency));
                    }
                }
            }

            // 4. Number of levels equals the critical path (no wasted stages).
            if (levels.size() == criticalPathLength(tasks)) {
                optimal++;
            }

            totalTasks += size;
        }

        assertEquals(graphs, optimal);

        report.append("| Random DAGs (1-300 tasks) | ").append(String.format("%,d", graphs))
                .append(" graphs, ").append(String.format("%,d", totalTasks)).append(" tasks, ")
                .append(String.format("%,d", totalEdges)).append(" dependencies | ")
                .append("**100%** valid orderings; **").append(optimal).append("/").append(graphs)
                .append("** use the minimum number of levels |\n");
    }

    @Test
    void detectsEveryCycle() {
        Random random = new Random(SEED + 1);
        int graphs = 1_000;
        int detected = 0;

        for (int g = 0; g < graphs; g++) {
            int size = 2 + random.nextInt(200);
            List<WorkflowTask> tasks = randomDag(random, size, 0.05);

            // Build a chain a -> ... -> b through existing edges, then close it.
            WorkflowTask a = tasks.get(random.nextInt(size));
            WorkflowTask b = a;
            int hops = 1 + random.nextInt(5);
            for (int h = 0; h < hops && !b.getDependencies().isEmpty(); h++) {
                b = b.getDependencies().iterator().next();
            }

            if (a == b) {
                a.getDependencies().add(a);           // self-dependency
            } else {
                b.getDependencies().add(a);           // b now (transitively) depends on itself
            }

            try {
                dag.resolveExecutionLevels(tasks);
            } catch (IllegalArgumentException expected) {
                detected++;
            }
        }

        assertEquals(graphs, detected);
        report.append("| Graphs with an injected cycle (incl. self-loops) | ").append(String.format("%,d", graphs))
                .append(" graphs | **").append(detected).append("/").append(graphs).append("** rejected |\n");
    }

    @Test
    void rejectsDependenciesFromAnotherWorkflow() {
        WorkflowTask outsider = new WorkflowTask("x", "X", "", 0);
        WorkflowTask task = new WorkflowTask("a", "A", "", 1);
        task.getDependencies().add(outsider);

        assertThrows(IllegalArgumentException.class, () -> dag.resolveExecutionLevels(List.of(task)));
        report.append("| Dependency pointing into another workflow | 1 graph | Rejected |\n");
    }

    @Test
    void schedulesLargeGraphsQuickly() {
        Random random = new Random(SEED + 2);
        StringBuilder rows = new StringBuilder();

        for (int size : new int[] {1_000, 10_000, 50_000}) {
            List<WorkflowTask> tasks = randomDag(random, size, 0.1);
            int edges = tasks.stream().mapToInt(t -> t.getDependencies().size()).sum();

            for (int warm = 0; warm < 3; warm++) {
                dag.resolveExecutionLevels(tasks);
            }

            double[] times = new double[7];
            for (int run = 0; run < times.length; run++) {
                long start = System.nanoTime();
                dag.resolveExecutionLevels(tasks);
                times[run] = (System.nanoTime() - start) / 1e6;
            }

            rows.append("| ").append(String.format("%,d", size)).append(" tasks / ")
                    .append(String.format("%,d", edges)).append(" edges | ")
                    .append(EvalReport.ms(EvalReport.percentile(times, 50))).append(" |\n");
        }

        EvalReport.write("dag-scale", """
                | Graph size | Time to compute the execution plan (p50 of 7) |
                |---|---:|
                """ + rows);
    }

    @AfterAll
    static void writeReport() {
        EvalReport.write("dag-correctness", """
                | Scenario | Input | Result |
                |---|---|---|
                """ + report);
    }
}
