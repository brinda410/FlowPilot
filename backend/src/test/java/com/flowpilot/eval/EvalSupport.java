package com.flowpilot.eval;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.flowpilot.dto.CreateWorkflowRequest;
import com.flowpilot.dto.TaskDefinitionRequest;
import com.flowpilot.model.User;
import com.flowpilot.model.Workspace;
import com.flowpilot.model.WorkspaceMembership;
import com.flowpilot.model.WorkspaceRole;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;

/** Shared fixtures for the Spring-based evals. */
final class EvalSupport {

    private EvalSupport() {
    }

    @TestConfiguration
    static class Config {
        @Bean
        EvalTaskExecutor evalTaskExecutor() {
            return new EvalTaskExecutor();
        }
    }

    static Long createWorkspace(
            UserRepository users,
            WorkspaceRepository workspaces,
            WorkspaceMembershipRepository memberships) {

        User user = users.save(new User(
                "eval-" + UUID.randomUUID() + "@flowpilot.test",
                "not-a-real-hash",
                "Eval User"));

        Workspace workspace = workspaces.save(new Workspace("Eval Workspace"));
        memberships.save(new WorkspaceMembership(user, workspace, WorkspaceRole.OWNER));
        return workspace.getId();
    }

    static TaskDefinitionRequest task(String key, String name, int maxRetries, String... dependsOn) {
        TaskDefinitionRequest task = new TaskDefinitionRequest();
        task.setKey(key);
        task.setName(name);
        task.setDescription("");
        task.setDependsOn(List.of(dependsOn));
        task.setMaxRetries(maxRetries);
        return task;
    }

    static CreateWorkflowRequest workflow(String name, List<TaskDefinitionRequest> tasks) {
        CreateWorkflowRequest request = new CreateWorkflowRequest();
        request.setName(name);
        request.setDescription("evaluation");
        request.setTasks(new ArrayList<>(tasks));
        return request;
    }

    static String unique(String prefix) {
        return prefix + UUID.randomUUID().toString().substring(0, 8);
    }
}
