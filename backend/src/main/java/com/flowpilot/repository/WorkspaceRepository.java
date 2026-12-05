package com.flowpilot.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.flowpilot.model.Workspace;

public interface WorkspaceRepository
        extends JpaRepository<Workspace, Long> {
}