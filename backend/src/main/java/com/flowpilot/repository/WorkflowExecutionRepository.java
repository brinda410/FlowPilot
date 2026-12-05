package com.flowpilot.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.flowpilot.model.WorkflowExecution;

public interface WorkflowExecutionRepository
        extends JpaRepository<WorkflowExecution, Long> {

    List<WorkflowExecution> findByWorkflowIdOrderByStartedAtDesc(
            Long workflowId);

    List<WorkflowExecution>
    findByWorkflowIdAndWorkflowWorkspaceIdOrderByStartedAtDesc(
            Long workflowId,
            Long workspaceId);

    Optional<WorkflowExecution> findByIdAndWorkflowWorkspaceId(
            Long executionId,
            Long workspaceId);
}