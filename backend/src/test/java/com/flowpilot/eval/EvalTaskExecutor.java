package com.flowpilot.eval;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.core.Ordered;

import com.flowpilot.model.TaskType;
import com.flowpilot.model.WorkflowTask;
import com.flowpilot.service.TaskExecutor;

/**
 * Test-only executor for SIMULATED tasks with controllable behaviour,
 * registered ahead of the real one (highest precedence):
 *
 *   SLEEP:200:name   sleeps 200 ms (simulates I/O-bound work)
 *   FLAKY:2:name     fails the first 2 attempts, then succeeds
 *   FAIL:name        always fails
 *   anything else    succeeds immediately
 *
 * It also counts how many times each task actually ran.
 */
public class EvalTaskExecutor implements TaskExecutor, Ordered {

    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final AtomicInteger total = new AtomicInteger();

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public boolean supports(TaskType type) {
        return type == TaskType.SIMULATED;
    }

    @Override
    public String execute(WorkflowTask task) {
        String name = task.getName();
        int attempt = calls.computeIfAbsent(name, key -> new AtomicInteger()).incrementAndGet();
        total.incrementAndGet();

        if (name.startsWith("FAIL:")) {
            throw new RuntimeException("Injected permanent failure");
        }

        if (name.startsWith("FLAKY:")) {
            int failures = Integer.parseInt(name.split(":")[1]);
            if (attempt <= failures) {
                throw new RuntimeException("Injected transient failure " + attempt + "/" + failures);
            }
        }

        if (name.startsWith("SLEEP:")) {
            try {
                Thread.sleep(Long.parseLong(name.split(":")[1]));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(exception);
            }
        }

        return "ok";
    }

    public int callsFor(String name) {
        AtomicInteger count = calls.get(name);
        return count == null ? 0 : count.get();
    }

    public int totalCalls() {
        return total.get();
    }
}
