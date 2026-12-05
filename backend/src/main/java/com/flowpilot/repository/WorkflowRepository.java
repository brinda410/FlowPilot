package com.flowpilot.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.flowpilot.model.Workflow;

public interface WorkflowRepository extends JpaRepository<Workflow, Long> {

    List<Workflow> findAllByWorkspaceIdAndDeletedAtIsNullOrderByCreatedAtDesc(
            Long workspaceId
    );

    Optional<Workflow> findByIdAndWorkspaceIdAndDeletedAtIsNull(
            Long id,
            Long workspaceId
    );

    Optional<Workflow> findByIdAndWorkspaceId(
            Long id,
            Long workspaceId
    );
}