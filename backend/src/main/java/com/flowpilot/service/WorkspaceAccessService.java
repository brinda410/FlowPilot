package com.flowpilot.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flowpilot.model.User;
import com.flowpilot.model.WorkspaceMembership;
import com.flowpilot.repository.UserRepository;
import com.flowpilot.repository.WorkspaceMembershipRepository;

@Service
public class WorkspaceAccessService {

    private final UserRepository userRepository;
    private final WorkspaceMembershipRepository membershipRepository;

    public WorkspaceAccessService(
            UserRepository userRepository,
            WorkspaceMembershipRepository membershipRepository) {
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
    }

    @Transactional(readOnly = true)
    public Long getCurrentWorkspaceId(String email) {

        User user = userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() ->
                        new NoSuchElementException("User account not found."));

        List<WorkspaceMembership> memberships =
                membershipRepository.findByUserId(user.getId());

        if (memberships.isEmpty()) {
            throw new NoSuchElementException(
                    "No workspace is associated with this account.");
        }

        return memberships.get(0).getWorkspace().getId();
    }
}