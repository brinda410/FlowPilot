package com.flowpilot.service;

import org.springframework.stereotype.Component;

import com.flowpilot.model.TaskType;
import com.flowpilot.model.WorkflowTask;

@Component
public class SimulatedTaskExecutor implements TaskExecutor {

    @Override
    public boolean supports(TaskType type) {
        return type == TaskType.SIMULATED;
    }

    @Override
    public String execute(WorkflowTask task) throws Exception {

        if (task.getName() == null || task.getName().isBlank()) {
            throw new IllegalArgumentException(
                    "Task name cannot be empty."
            );
        }

        Thread.sleep(500);

        if (task.getName().startsWith("FAIL:")) {
            throw new RuntimeException(
                    "Simulated task failure for testing."
            );
        }

        return "Simulated task completed successfully.";
    }
}