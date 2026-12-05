package com.flowpilot.auth;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flowpilot.auth.dto.AuthResponse;
import com.flowpilot.auth.dto.LoginRequest;
import com.flowpilot.auth.dto.RegisterRequest;
import com.flowpilot.model.User;
import com.flowpilot.model.Workspace;
import com.flowpilot.model.WorkspaceMembership;
import com.flowpilot.model.WorkspaceRole;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;
import com.flowpilot.repository.WorkspaceRepository;
import com.flowpilot.security.JwtService;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            WorkspaceRepository workspaceRepository,
            WorkspaceMembershipRepository membershipRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService) {

        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.membershipRepository = membershipRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {

        String email = normalizeEmail(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException(
                    "An account with this email already exists."
            );
        }

        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "Password must not exceed 72 UTF-8 bytes."
            );
        }

        User user = new User(
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim()
        );

        user = userRepository.saveAndFlush(user);

        Workspace workspace = workspaceRepository.save(
                new Workspace(request.fullName().trim() + "'s Workspace")
        );

        WorkspaceMembership membership = new WorkspaceMembership(
                user,
                workspace,
                WorkspaceRole.OWNER
        );

        membershipRepository.save(membership);

        return createResponse(user, workspace);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {

        String email = normalizeEmail(request.email());

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                email,
                                request.password()
                        )
                );

        String authenticatedEmail = authentication.getName();

        User user = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() ->
                        new IllegalArgumentException("User account not found.")
                );

        List<WorkspaceMembership> memberships =
                membershipRepository.findByUserId(user.getId());

        if (memberships.isEmpty()) {
            throw new IllegalStateException(
                    "No workspace is associated with this account."
            );
        }

        Workspace workspace = memberships.get(0).getWorkspace();

        return createResponse(user, workspace);
    }

    @Transactional(readOnly = true)
    public User getCurrentUser(String email) {

        return userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() ->
                        new IllegalArgumentException("User account not found.")
                );
    }

    private AuthResponse createResponse(User user, Workspace workspace) {

        String token = jwtService.generateToken(user.getEmail());

        return new AuthResponse(
                token,
                "Bearer",
                jwtService.getExpirationMs() / 1000,
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                workspace.getId(),
                workspace.getName()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}