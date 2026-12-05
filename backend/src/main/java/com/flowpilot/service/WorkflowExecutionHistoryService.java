package com.flowpilot.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flowpilot.dto.ExecutionResponse;
import com.flowpilot.model.TaskExecution;
import com.flowpilot.model.WorkflowExecution;
import com.flowpilot.repository.WorkflowExecutionRepository;

@Service
public class WorkflowExecutionHistoryService {

    private final WorkflowExecutionRepository executionRepository;

    public WorkflowExecutionHistoryService(
            WorkflowExecutionRepository executionRepository) {
        this.executionRepository = executionRepository;
    }

    @Transactional(readOnly = true)
    public List<ExecutionResponse> getWorkflowExecutions(
            Long workflowId,
            Long workspaceId) {

        return executionRepository
                .findByWorkflowIdAndWorkflowWorkspaceIdOrderByStartedAtDesc(
                        workflowId,
                        workspaceId
                )
                .stream()
                .map(this::convertToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ExecutionResponse getExecutionById(
            Long executionId,
            Long workspaceId) {

        WorkflowExecution execution = executionRepository
                .findByIdAndWorkflowWorkspaceId(
                        executionId,
                        workspaceId
                )
                .orElseThrow(() -> new NoSuchElementException(
                        "Execution not found."
                ));

        return convertToResponse(execution);
    }

    private ExecutionResponse convertToResponse(
            WorkflowExecution execution) {

        List<ExecutionResponse.TaskExecutionResponse> tasks =
                execution.getTaskExecutions()
                        .stream()
                        .map(this::convertTaskToResponse)
                        .toList();

        return new ExecutionResponse(
                execution.getId(),
                execution.getWorkflow().getId(),
                execution.getWorkflow().getName(),
                execution.getStatus(),
                execution.getStartedAt(),
                execution.getCompletedAt(),
                execution.getErrorMessage(),
                tasks
        );
    }

    private ExecutionResponse.TaskExecutionResponse convertTaskToResponse(
            TaskExecution task) {

        return new ExecutionResponse.TaskExecutionResponse(
                task.getId(),
                task.getTaskKey(),
                task.getTaskName(),
                task.getStatus().name(),
                task.getRetryCount(),
                task.getStartedAt(),
                task.getCompletedAt(),
                task.getErrorMessage(),
                task.getOutput()
        );
    }
}