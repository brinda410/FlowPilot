package com.flowpilot.service;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

import com.flowpilot.model.WorkflowTask;

class DagExecutionServiceTest {

    private final DagExecutionService dagService =
            new DagExecutionService();

    // Test 1: Independent tasks should execute in parallel
    @Test
    void shouldExecuteIndependentTasksInSameLevel() {

        WorkflowTask taskA =
                new WorkflowTask("task-a", "Task A", "", 1);

        WorkflowTask taskB =
                new WorkflowTask("task-b", "Task B", "", 2);

        List<List<WorkflowTask>> levels =
                dagService.resolveExecutionLevels(
                        List.of(taskA, taskB)
                );

        assertEquals(1, levels.size());

        assertEquals(
                Set.of(taskA, taskB),
                Set.copyOf(levels.get(0))
        );
    }

    // Test 2: Sequential dependencies must be respected
    @Test
    void shouldRespectTaskDependencies() {

        WorkflowTask taskA =
                new WorkflowTask("task-a", "Task A", "", 1);

        WorkflowTask taskB =
                new WorkflowTask("task-b", "Task B", "", 2);

        WorkflowTask taskC =
                new WorkflowTask("task-c", "Task C", "", 3);

        taskB.getDependencies().add(taskA);
        taskC.getDependencies().add(taskB);

        List<List<WorkflowTask>> levels =
                dagService.resolveExecutionLevels(
                        List.of(taskA, taskB, taskC)
                );

        assertEquals(3, levels.size());
        assertEquals(taskA, levels.get(0).get(0));
        assertEquals(taskB, levels.get(1).get(0));
        assertEquals(taskC, levels.get(2).get(0));
    }

    // Test 3: Diamond dependencies must execute correctly
    @Test
    void shouldExecuteDiamondDependenciesCorrectly() {

        WorkflowTask a =
                new WorkflowTask("a", "A", "", 1);

        WorkflowTask b =
                new WorkflowTask("b", "B", "", 2);

        WorkflowTask c =
                new WorkflowTask("c", "C", "", 3);

        WorkflowTask d =
                new WorkflowTask("d", "D", "", 4);

        b.getDependencies().add(a);
        c.getDependencies().add(a);

        d.getDependencies().add(b);
        d.getDependencies().add(c);

        List<List<WorkflowTask>> levels =
                dagService.resolveExecutionLevels(
                        List.of(a, b, c, d)
                );

        assertEquals(3, levels.size());
        assertEquals(1, levels.get(0).size());
        assertEquals(2, levels.get(1).size());
        assertEquals(1, levels.get(2).size());
    }

    // Test 4: Circular dependencies must be rejected
    @Test
    void shouldRejectCircularDependencies() {

        WorkflowTask a =
                new WorkflowTask("a", "A", "", 1);

        WorkflowTask b =
                new WorkflowTask("b", "B", "", 2);

        a.getDependencies().add(b);
        b.getDependencies().add(a);

        assertThrows(
                IllegalArgumentException.class,
                () -> dagService.resolveExecutionLevels(
                        List.of(a, b)
                )
        );
    }

    // Test 5: External workflow dependencies must be rejected
    @Test
    void shouldRejectDependenciesOutsideWorkflow() {

        WorkflowTask a =
                new WorkflowTask("a", "A", "", 1);

        WorkflowTask external =
                new WorkflowTask("external", "External", "", 2);

        a.getDependencies().add(external);

        assertThrows(
                IllegalArgumentException.class,
                () -> dagService.resolveExecutionLevels(
                        List.of(a)
                )
        );
    }
}