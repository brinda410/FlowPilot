package com.flowpilot.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.flowpilot.model.WorkspaceMembership;

public interface WorkspaceMembershipRepository
        extends JpaRepository<WorkspaceMembership, Long> {

    List<WorkspaceMembership> findByUserId(Long userId);

    Optional<WorkspaceMembership> findByUserIdAndWorkspaceId(
            Long userId,
            Long workspaceId
    );

    boolean existsByUserIdAndWorkspaceId(
            Long userId,
            Long workspaceId
    );
}