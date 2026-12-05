package com.flowpilot.service;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.flowpilot.dto.CreateWorkflowRequest;
import com.flowpilot.dto.TaskDefinitionRequest;
import com.flowpilot.model.User;
import com.flowpilot.model.Workspace;
import com.flowpilot.model.WorkspaceMembership;
import com.flowpilot.model.WorkspaceRole;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;
import com.flowpilot.security.JwtService;

@SpringBootTest
@AutoConfigureMockMvc
class WorkflowSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipRepository membershipRepository;

    @Test
    void shouldRejectUnauthenticatedRequests() throws Exception {

        mockMvc.perform(get("/api/workflows"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectInvalidJwtTokens() throws Exception {

        mockMvc.perform(
                get("/api/workflows")
                        .header("Authorization", "Bearer invalid.jwt.token")
        ).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldAllowAuthenticatedRequests() throws Exception {

        TestAccount account = createAccount("authenticated-user");

        String token = jwtService.generateToken(account.email());

        mockMvc.perform(
                get("/api/workflows")
                        .header("Authorization", "Bearer " + token)
        ).andExpect(status().isOk());
    }

    @Test
    void shouldPreventCrossWorkspaceAccessThroughHttp() throws Exception {

        TestAccount userA = createAccount("http-user-a");
        TestAccount userB = createAccount("http-user-b");

        // Create a private workflow inside User A's workspace.
        CreateWorkflowRequest request = new CreateWorkflowRequest();
        request.setName("User A Private Workflow");
        request.setDescription("Workspace isolation HTTP test");

        TaskDefinitionRequest task = new TaskDefinitionRequest();
        task.setKey("task1");
        task.setName("Private Task");
        task.setDescription("User A private task");
        task.setDependsOn(List.of());
        task.setMaxRetries(1);

        request.setTasks(List.of(task));

        var workflow = workflowService.createWorkflow(
                request,
                userA.workspaceId()
        );

        String userAToken = jwtService.generateToken(userA.email());
        String userBToken = jwtService.generateToken(userB.email());

        // User A must be able to access their own workflow.
        mockMvc.perform(
                get("/api/workflows/" + workflow.id())
                        .header("Authorization", "Bearer " + userAToken)
        ).andExpect(status().isOk());

        // User B must not be able to access User A's workflow.
        mockMvc.perform(
                get("/api/workflows/" + workflow.id())
                        .header("Authorization", "Bearer " + userBToken)
        ).andExpect(status().is4xxClientError());
    }

    private TestAccount createAccount(String prefix) {

        String email = prefix + "-" + UUID.randomUUID() + "@flowpilot.test";

        User user = userRepository.save(
                new User(
                        email,
                        "test-password-hash",
                        "HTTP Integration User"
                )
        );

        Workspace workspace = workspaceRepository.save(
                new Workspace(prefix + " Workspace")
        );

        membershipRepository.save(
                new WorkspaceMembership(
                        user,
                        workspace,
                        WorkspaceRole.OWNER
                )
        );

        return new TestAccount(email, workspace.getId());
    }

    private record TestAccount(String email, Long workspaceId) {
    }
}