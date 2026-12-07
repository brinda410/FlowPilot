package com.flowpilot.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * Atomically moves an execution from QUEUED to RUNNING.
     * Returns 1 for the caller that wins the claim and 0 for every
     * duplicate delivery, so only one consumer ever runs the plan.
     */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE WorkflowExecution e "
            + "SET e.status = com.flowpilot.model.WorkflowStatus.RUNNING "
            + "WHERE e.id = :id "
            + "AND e.status = com.flowpilot.model.WorkflowStatus.QUEUED")
    int claimQueued(@Param("id") Long id);
}
