package com.flowpilot.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.flowpilot.model.WorkflowStatus;

public record ExecutionResponse(
        Long executionId,
        Long workflowId,
        String workflowName,
        WorkflowStatus status,
        LocalDateTime startedAt,
        LocalDateTime completedAt,
        String errorMessage,
        List<TaskExecutionResponse> tasks
) {

    public record TaskExecutionResponse(
            Long id,
            String taskKey,
            String taskName,
            String status,
            int retryCount,
            LocalDateTime startedAt,
            LocalDateTime completedAt,
            String errorMessage,
            String output
    ) {
    }
}