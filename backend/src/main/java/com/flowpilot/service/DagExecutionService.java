package com.flowpilot.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.flowpilot.model.WorkflowTask;

@Service
public class DagExecutionService {

    public List<List<WorkflowTask>> resolveExecutionLevels(
            List<WorkflowTask> tasks) {

        Set<WorkflowTask> taskSet = new HashSet<>(tasks);

        Map<WorkflowTask, Integer> inDegree = new HashMap<>();
        Map<WorkflowTask, List<WorkflowTask>> adjacencyList =
                new HashMap<>();

        for (WorkflowTask task : tasks) {
            inDegree.put(task, 0);
            adjacencyList.put(task, new ArrayList<>());
        }

        for (WorkflowTask task : tasks) {

            for (WorkflowTask dependency : task.getDependencies()) {

                if (!taskSet.contains(dependency)) {
                    throw new IllegalArgumentException(
                            "Task dependency belongs to another workflow."
                    );
                }

                adjacencyList.get(dependency).add(task);

                inDegree.put(
                        task,
                        inDegree.get(task) + 1
                );
            }
        }

        Queue<WorkflowTask> readyTasks = new LinkedList<>();

        for (Map.Entry<WorkflowTask, Integer> entry
                : inDegree.entrySet()) {

            if (entry.getValue() == 0) {
                readyTasks.offer(entry.getKey());
            }
        }

        List<List<WorkflowTask>> executionLevels =
                new ArrayList<>();

        int processedTasks = 0;

        while (!readyTasks.isEmpty()) {

            int levelSize = readyTasks.size();

            List<WorkflowTask> currentLevel =
                    new ArrayList<>();

            for (int i = 0; i < levelSize; i++) {

                WorkflowTask task = readyTasks.poll();

                currentLevel.add(task);
                processedTasks++;

                for (WorkflowTask dependent
                        : adjacencyList.get(task)) {

                    int remainingDependencies =
                            inDegree.get(dependent) - 1;

                    inDegree.put(
                            dependent,
                            remainingDependencies
                    );

                    if (remainingDependencies == 0) {
                        readyTasks.offer(dependent);
                    }
                }
            }

            executionLevels.add(currentLevel);
        }

        if (processedTasks != tasks.size()) {
            throw new IllegalArgumentException(
                    "Circular dependency detected in workflow."
            );
        }

        return executionLevels;
    }
}