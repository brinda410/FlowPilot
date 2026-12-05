package com.flowpilot.auth.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Long userId,
        String fullName,
        String email,
        Long workspaceId,
        String workspaceName
) {}