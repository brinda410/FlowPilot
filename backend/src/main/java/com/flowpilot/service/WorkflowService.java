package com.flowpilot.service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowpilot.dto.CreateWorkflowRequest;
import com.flowpilot.dto.TaskDefinitionRequest;
import com.flowpilot.dto.WorkflowResponse;
import com.flowpilot.model.TaskType;
import com.flowpilot.model.Workflow;
import com.flowpilot.model.WorkflowStatus;
import com.flowpilot.model.WorkflowTask;
import com.flowpilot.model.Workspace;
import com.flowpilot.repository.WorkflowRepository;
import com.flowpilot.repository.WorkspaceRepository;

@Service
public class WorkflowService {

    private final WorkflowRepository workflowRepository;
    private final WorkspaceRepository workspaceRepository;
    private final DagExecutionService dagExecutionService;
    private final ObjectMapper objectMapper;

    public WorkflowService(
            WorkflowRepository workflowRepository,
            WorkspaceRepository workspaceRepository,
            DagExecutionService dagExecutionService,
            ObjectMapper objectMapper) {

        this.workflowRepository = workflowRepository;
        this.workspaceRepository = workspaceRepository;
        this.dagExecutionService = dagExecutionService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public WorkflowResponse createWorkflow(
            CreateWorkflowRequest request,
            Long workspaceId) {

        if (request.getTasks() == null || request.getTasks().isEmpty()) {
            throw new IllegalArgumentException(
                    "A workflow must contain at least one task."
            );
        }

        Workspace workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Workspace not found."
                ));

        Workflow workflow = new Workflow(
                request.getName().trim(),
                request.getDescription(),
                workspace
        );

        Map<String, WorkflowTask> taskMap = new LinkedHashMap<>();

        // Create tasks and validate unique keys.
        for (int i = 0; i < request.getTasks().size(); i++) {

            TaskDefinitionRequest taskRequest = request.getTasks().get(i);

            if (taskRequest == null) {
                throw new IllegalArgumentException(
                        "Task definition cannot be null."
                );
            }

            String key = taskRequest.getKey().trim();

            if (taskMap.containsKey(key)) {
                throw new IllegalArgumentException(
                        "Duplicate task key: " + key
                );
            }

            WorkflowTask task = new WorkflowTask(
                    key,
                    taskRequest.getName().trim(),
                    taskRequest.getDescription(),
                    i
            );

            task.setMaxRetries(taskRequest.getMaxRetries());

            TaskType type = taskRequest.getType() != null
                    ? taskRequest.getType()
                    : TaskType.SIMULATED;

            task.setType(type);

            Map<String, Object> config = taskRequest.getConfig();

            if (config == null) {
                config = Map.of();
            }

            task.setConfig(serializeConfig(config));

            taskMap.put(key, task);
            workflow.addTask(task);
        }

        // Resolve task dependencies.
        for (TaskDefinitionRequest taskRequest : request.getTasks()) {

            WorkflowTask task = taskMap.get(taskRequest.getKey().trim());

            Set<String> uniqueDependencies = new HashSet<>();

            if (taskRequest.getDependsOn() == null) {
                throw new IllegalArgumentException(
                        "Dependencies cannot be null for task '"
                                + task.getTaskKey() + "'."
                );
            }

            for (String dependencyKey : taskRequest.getDependsOn()) {

                if (dependencyKey == null || dependencyKey.isBlank()) {
                    throw new IllegalArgumentException(
                            "Dependency key cannot be empty."
                    );
                }

                String normalizedKey = dependencyKey.trim();

                if (!uniqueDependencies.add(normalizedKey)) {
                    throw new IllegalArgumentException(
                            "Duplicate dependency '" + normalizedKey
                                    + "' in task '" + task.getTaskKey() + "'."
                    );
                }

                if (normalizedKey.equals(task.getTaskKey())) {
                    throw new IllegalArgumentException(
                            "A task cannot depend on itself: "
                                    + task.getTaskKey()
                    );
                }

                WorkflowTask dependency = taskMap.get(normalizedKey);

                if (dependency == null) {
                    throw new IllegalArgumentException(
                            "Unknown dependency '" + normalizedKey
                                    + "' in task '" + task.getTaskKey() + "'."
                    );
                }

                task.getDependencies().add(dependency);
            }
        }

        // Validate DAG and calculate execution levels.
        List<List<WorkflowTask>> levels =
                dagExecutionService.resolveExecutionLevels(
                        workflow.getTasks()
                );

        // Assign execution order based on dependency levels.
        int executionOrder = 0;

        for (List<WorkflowTask> level : levels) {
            for (WorkflowTask task : level) {
                task.setExecutionOrder(executionOrder++);
            }
        }

        Workflow savedWorkflow = workflowRepository.save(workflow);

        return convertToResponse(savedWorkflow);
    }

    // ---------------------------------------------------------
    // GET ACTIVE WORKFLOWS
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public List<WorkflowResponse> getAllWorkflows(Long workspaceId) {

        return workflowRepository
                .findAllByWorkspaceIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                        workspaceId
                )
                .stream()
                .map(this::convertToResponse)
                .toList();
    }

    // ---------------------------------------------------------
    // GET ACTIVE WORKFLOW
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public WorkflowResponse getWorkflowById(
            Long id,
            Long workspaceId) {

        Workflow workflow = workflowRepository
                .findByIdAndWorkspaceIdAndDeletedAtIsNull(
                        id,
                        workspaceId
                )
                .orElseThrow(() -> new NoSuchElementException(
                        "Workflow not found."
                ));

        return convertToResponse(workflow);
    }

    // ---------------------------------------------------------
    // VERIFY WORKFLOW OWNERSHIP FOR HISTORY
    // ---------------------------------------------------------

    @Transactional(readOnly = true)
    public void verifyWorkflowExistsInWorkspace(
            Long id,
            Long workspaceId) {

        workflowRepository.findByIdAndWorkspaceId(id, workspaceId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Workflow not found."
                ));
    }

    // ---------------------------------------------------------
    // SOFT DELETE WORKFLOW
    // ---------------------------------------------------------

    @Transactional
    public void deleteWorkflow(
            Long id,
            Long workspaceId) {

        Workflow workflow = workflowRepository
                .findByIdAndWorkspaceIdAndDeletedAtIsNull(
                        id,
                        workspaceId
                )
                .orElseThrow(() -> new NoSuchElementException(
                        "Workflow not found."
                ));

        if (workflow.getStatus() == WorkflowStatus.RUNNING
                || workflow.getStatus() == WorkflowStatus.QUEUED) {

            throw new IllegalStateException(
                    "Cannot delete a workflow while it has an active execution."
            );
        }

        workflow.softDelete();

        // No physical deletion.
        // Workflow tasks and execution history remain in the database.
    }

    // ---------------------------------------------------------
    // CONFIG SERIALIZATION
    // ---------------------------------------------------------

    private String serializeConfig(Map<String, Object> config) {

        try {
            return objectMapper.writeValueAsString(config);

        } catch (JsonProcessingException exception) {

            throw new IllegalArgumentException(
                    "Task configuration must contain valid JSON-compatible values.",
                    exception
            );
        }
    }

    // ---------------------------------------------------------
    // RESPONSE MAPPING
    // ---------------------------------------------------------

    private WorkflowResponse convertToResponse(Workflow workflow) {

        List<WorkflowResponse.TaskResponse> taskResponses =
                workflow.getTasks()
                        .stream()
                        .map(task -> new WorkflowResponse.TaskResponse(
                                task.getId(),
                                task.getTaskKey(),
                                task.getName(),
                                task.getDescription(),
                                task.getType(),
                                task.getStatus().name(),
                                task.getMaxRetries(),
                                task.getRetryCount(),
                                task.getExecutionOrder(),
                                task.getDependencies()
                                        .stream()
                                        .map(WorkflowTask::getTaskKey)
                                        .sorted()
                                        .toList()
                        ))
                        .toList();

        return new WorkflowResponse(
                workflow.getId(),
                workflow.getName(),
                workflow.getDescription(),
                workflow.getStatus(),
                workflow.getCreatedAt(),
                taskResponses
        );
    }
}