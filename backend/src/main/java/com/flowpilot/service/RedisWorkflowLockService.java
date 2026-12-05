package com.flowpilot.service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class RedisWorkflowLockService {

    private static final String LOCK_PREFIX =
            "flowpilot:lock:workflow:";

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    if redis.call('GET', KEYS[1]) == ARGV[1] then
                        return redis.call('DEL', KEYS[1])
                    else
                        return 0
                    end
                    """,
                    Long.class
            );

    private final StringRedisTemplate redisTemplate;
    private final boolean enabled;
    private final long leaseSeconds;

    public RedisWorkflowLockService(
            StringRedisTemplate redisTemplate,
            @Value("${flowpilot.redis.lock.enabled:true}")
            boolean enabled,
            @Value("${flowpilot.redis.lock.lease-seconds:86400}")
            long leaseSeconds) {

        if (leaseSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Redis lock lease must be greater than zero."
            );
        }

        this.redisTemplate = redisTemplate;
        this.enabled = enabled;
        this.leaseSeconds = leaseSeconds;
    }

    public LockHandle acquire(
            Long workspaceId,
            Long workflowId) {

        if (workspaceId == null || workflowId == null) {
            throw new IllegalArgumentException(
                    "Workspace ID and workflow ID are required."
            );
        }

        if (!enabled) {
            return new LockHandle(null, null, false);
        }

        String key = LOCK_PREFIX
                + workspaceId
                + ":"
                + workflowId;

        String token = UUID.randomUUID().toString();

        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                key,
                token,
                Duration.ofSeconds(leaseSeconds)
        );

        if (!Boolean.TRUE.equals(acquired)) {
            throw new IllegalStateException(
                    "This workflow is already being executed."
            );
        }

        return new LockHandle(key, token, true);
    }

    public void release(LockHandle handle) {

        if (handle == null || !handle.enabled()) {
            return;
        }

        redisTemplate.execute(
                RELEASE_SCRIPT,
                List.of(handle.key()),
                handle.token()
        );
    }

    public record LockHandle(
            String key,
            String token,
            boolean enabled) {
    }
}