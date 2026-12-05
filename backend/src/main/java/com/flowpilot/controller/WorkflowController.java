package com.flowpilot.controller;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.flowpilot.dto.CreateWorkflowRequest;
import com.flowpilot.dto.ExecutionResponse;
import com.flowpilot.dto.WorkflowResponse;
import com.flowpilot.service.WorkflowExecutionHistoryService;
import com.flowpilot.service.WorkflowExecutionPersistenceService;
import com.flowpilot.service.WorkflowExecutionPersistenceService.ExecutionPlan;
import com.flowpilot.service.WorkflowService;
import com.flowpilot.service.WorkspaceAccessService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class WorkflowController {

    private final WorkflowService workflowService;
    private final WorkflowExecutionPersistenceService persistenceService;
    private final WorkflowExecutionHistoryService historyService;
    private final WorkspaceAccessService workspaceAccessService;

    public WorkflowController(
            WorkflowService workflowService,
            WorkflowExecutionPersistenceService persistenceService,
            WorkflowExecutionHistoryService historyService,
            WorkspaceAccessService workspaceAccessService) {

        this.workflowService = workflowService;
        this.persistenceService = persistenceService;
        this.historyService = historyService;
        this.workspaceAccessService = workspaceAccessService;
    }

    // ---------------------------------------------------------
    // CREATE WORKFLOW
    // ---------------------------------------------------------

    @PostMapping("/workflows")
    public ResponseEntity<WorkflowResponse> createWorkflow(
            @Valid @RequestBody CreateWorkflowRequest request,
            Authentication authentication) {

        Long workspaceId = getWorkspaceId(authentication);

        WorkflowResponse response =
                workflowService.createWorkflow(request, workspaceId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ---------------------------------------------------------
    // GET ALL ACTIVE WORKFLOWS
    // ---------------------------------------------------------

    @GetMapping("/workflows")
    public ResponseEntity<List<WorkflowResponse>> getAllWorkflows(
            Authentication authentication) {

        Long workspaceId = getWorkspaceId(authentication);

        return ResponseEntity.ok(
                workflowService.getAllWorkflows(workspaceId)
        );
    }

    // ---------------------------------------------------------
    // GET WORKFLOW
    // ---------------------------------------------------------

    @GetMapping("/workflows/{id}")
    public ResponseEntity<WorkflowResponse> getWorkflowById(
            @PathVariable Long id,
            Authentication authentication) {

        Long workspaceId = getWorkspaceId(authentication);

        return ResponseEntity.ok(
                workflowService.getWorkflowById(id, workspaceId)
        );
    }

    // ---------------------------------------------------------
    // DELETE WORKFLOW - SOFT DELETE
    // ---------------------------------------------------------

    @DeleteMapping("/workflows/{id}")
    public ResponseEntity<Void> deleteWorkflow(
            @PathVariable Long id,
            Authentication authentication) {

        Long workspaceId = getWorkspaceId(authentication);

        workflowService.deleteWorkflow(id, workspaceId);

        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------
    // ASYNCHRONOUS WORKFLOW EXECUTION
    // ---------------------------------------------------------

    @PostMapping("/workflows/{id}/execute")
    public ResponseEntity<ExecutionResponse> executeWorkflow(
            @PathVariable Long id,
            Authentication authentication) {

        Long workspaceId = getWorkspaceId(authentication);

        ExecutionPlan plan = persistenceService.enqueue(
                id,
                workspaceId
        );

        ExecutionResponse response =
                historyService.getExecutionById(
                        plan.executionId(),
                        workspaceId
                );

        return ResponseEntity
                .accepted()
                .body(response);
    }

    // ---------------------------------------------------------
    // GET WORKFLOW EXECUTION HISTORY
    // ---------------------------------------------------------

    @GetMapping("/workflows/{id}/executions")
    public ResponseEntity<List<ExecutionResponse>> getWorkflowExecutions(
            @PathVariable Long id,
            Authentication authentication) {

        Long workspaceId = getWorkspaceId(authentication);

        // Allows history access even after workflow soft deletion.
        workflowService.verifyWorkflowExistsInWorkspace(id, workspaceId);

        return ResponseEntity.ok(
                historyService.getWorkflowExecutions(
                        id,
                        workspaceId
                )
        );
    }

    // ---------------------------------------------------------
    // GET EXECUTION BY ID
    // ---------------------------------------------------------

    @GetMapping("/executions/{executionId}")
    public ResponseEntity<ExecutionResponse> getExecutionById(
            @PathVariable Long executionId,
            Authentication authentication) {

        Long workspaceId = getWorkspaceId(authentication);

        return ResponseEntity.ok(
                historyService.getExecutionById(
                        executionId,
                        workspaceId
                )
        );
    }

    // ---------------------------------------------------------
    // AUTHENTICATED WORKSPACE
    // ---------------------------------------------------------

    private Long getWorkspaceId(Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new NoSuchElementException(
                    "Authenticated user not found."
            );
        }

        return workspaceAccessService.getCurrentWorkspaceId(
                authentication.getName()
        );
    }
}