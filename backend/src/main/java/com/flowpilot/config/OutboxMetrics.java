package com.flowpilot.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Configuration;

import com.flowpilot.repository.OutboxEventRepository;

/**
 * Exposes outbox health as gauges: how many events are waiting to be
 * published, and how many were parked after exhausting their retries.
 * A growing backlog is the first sign that Kafka is unreachable.
 */
@Configuration
public class OutboxMetrics {

    public OutboxMetrics(MeterRegistry registry, OutboxEventRepository repository) {
        Gauge.builder("flowpilot.outbox.backlog", repository, r -> r.countByStatus("PENDING"))
                .description("Outbox events waiting to be published")
                .register(registry);

        Gauge.builder("flowpilot.outbox.parked", repository, r -> r.countByStatus("FAILED"))
                .description("Outbox events parked after 10 failed attempts")
                .register(registry);
    }
}
