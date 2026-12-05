package com.flowpilot.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.flowpilot.model.TaskType;
import com.flowpilot.model.WorkflowStatus;

public record WorkflowResponse(
        Long id,
        String name,
        String description,
        WorkflowStatus status,
        LocalDateTime createdAt,
        List<TaskResponse> tasks
) {

    public record TaskResponse(
            Long id,
            String taskKey,
            String name,
            String description,
            TaskType type,
            String status,
            int maxRetries,
            int retryCount,
            int executionOrder,
            List<String> dependencies
    ) {}
}