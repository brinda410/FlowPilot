package com.flowpilot.service;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.flowpilot.dto.CreateWorkflowRequest;
import com.flowpilot.dto.ExecutionResponse;
import com.flowpilot.dto.TaskDefinitionRequest;
import com.flowpilot.model.User;
import com.flowpilot.model.WorkflowStatus;
import com.flowpilot.model.Workspace;
import com.flowpilot.model.WorkspaceMembership;
import com.flowpilot.model.WorkspaceRole;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;

@SpringBootTest
class TaskExecutionIntegrationTest {

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private WorkflowExecutionHistoryService historyService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipRepository membershipRepository;

    @Test
    void shouldExecuteWorkflowAndPersistExecutionHistory() {

        Long workspaceId = createWorkspace("integration-owner");

        CreateWorkflowRequest request = createWorkflowRequest();

        var workflow = workflowService.createWorkflow(
                request,
                workspaceId
        );

        assertNotNull(workflow.id());

        taskExecutionService.executeWorkflow(
                workflow.id(),
                workspaceId
        );

        List<ExecutionResponse> executions =
                historyService.getWorkflowExecutions(
                        workflow.id(),
                        workspaceId
                );

        assertEquals(1, executions.size());

        ExecutionResponse execution = executions.get(0);

        assertNotNull(execution.executionId());
        assertEquals(WorkflowStatus.COMPLETED, execution.status());
        assertNotNull(execution.completedAt());

        assertEquals(2, execution.tasks().size());

        assertTrue(
                execution.tasks().stream()
                        .allMatch(task ->
                                task.status().equals("COMPLETED"))
        );

        assertTrue(
                execution.tasks().stream()
                        .allMatch(task ->
                                task.completedAt() != null)
        );

        assertTrue(
                execution.tasks().stream()
                        .allMatch(task ->
                                task.retryCount() == 0)
        );
    }

    @Test
    void shouldPreventCrossWorkspaceWorkflowAccess() {

        // Create two independent users and workspaces.
        Long userAWorkspace = createWorkspace("user-a");
        Long userBWorkspace = createWorkspace("user-b");

        // User A creates a workflow.
        var workflow = workflowService.createWorkflow(
                createWorkflowRequest(),
                userAWorkspace
        );

        assertNotNull(workflow.id());

        // User A executes the workflow.
        taskExecutionService.executeWorkflow(
                workflow.id(),
                userAWorkspace
        );

        // User A can see their own workflow.
        var userAWorkflows =
                workflowService.getAllWorkflows(userAWorkspace);

        assertEquals(1, userAWorkflows.size());

        // User B must not see User A's workflow.
        var userBWorkflows =
                workflowService.getAllWorkflows(userBWorkspace);

        assertTrue(userBWorkflows.isEmpty());

        // User B cannot retrieve User A's workflow.
        assertThrows(
                NoSuchElementException.class,
                () -> workflowService.getWorkflowById(
                        workflow.id(),
                        userBWorkspace
                )
        );

        // User B cannot execute User A's workflow.
        assertThrows(
                NoSuchElementException.class,
                () -> taskExecutionService.executeWorkflow(
                        workflow.id(),
                        userBWorkspace
                )
        );

        // User A can retrieve their execution history.
        List<ExecutionResponse> executions =
                historyService.getWorkflowExecutions(
                        workflow.id(),
                        userAWorkspace
                );

        assertEquals(1, executions.size());

        Long executionId = executions.get(0).executionId();

        assertNotNull(executionId);

        // User B cannot retrieve User A's execution history.
        assertTrue(
                historyService.getWorkflowExecutions(
                        workflow.id(),
                        userBWorkspace
                ).isEmpty()
        );

        // User B cannot retrieve an individual execution.
        assertThrows(
                NoSuchElementException.class,
                () -> historyService.getExecutionById(
                        executionId,
                        userBWorkspace
                )
        );
    }

    private Long createWorkspace(String prefix) {

        User user = new User(
                prefix + "-" + UUID.randomUUID() + "@flowpilot.test",
                "test-password-hash",
                "Integration Test User"
        );

        user = userRepository.save(user);

        Workspace workspace = new Workspace(
                prefix + " Workspace"
        );

        workspace = workspaceRepository.save(workspace);

        WorkspaceMembership membership = new WorkspaceMembership(
                user,
                workspace,
                WorkspaceRole.OWNER
        );

        membershipRepository.save(membership);

        return workspace.getId();
    }

    private CreateWorkflowRequest createWorkflowRequest() {

        TaskDefinitionRequest task1 = new TaskDefinitionRequest();
        task1.setKey("download");
        task1.setName("Download Data");
        task1.setDescription("Download source data");
        task1.setDependsOn(List.of());
        task1.setMaxRetries(2);

        TaskDefinitionRequest task2 = new TaskDefinitionRequest();
        task2.setKey("process");
        task2.setName("Process Data");
        task2.setDescription("Process downloaded data");
        task2.setDependsOn(List.of("download"));
        task2.setMaxRetries(2);

        CreateWorkflowRequest request = new CreateWorkflowRequest();
        request.setName("Integration Test Workflow");
        request.setDescription("Tests workspace isolation");
        request.setTasks(List.of(task1, task2));

        return request;
    }
}