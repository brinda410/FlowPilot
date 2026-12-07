package com.flowpilot.service;

import java.util.List;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.flowpilot.model.OutboxEvent;

@Service
public class OutboxPublisherService {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisherService.class);

    private final OutboxClaimService claimService;
    private final OutboxStatusService statusService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;
    private final MeterRegistry metrics;

    public OutboxPublisherService(
            OutboxClaimService claimService,
            OutboxStatusService statusService,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${flowpilot.kafka.topics.executions:workflow-executions}")
            String topic,
            MeterRegistry metrics) {

        this.claimService = claimService;
        this.statusService = statusService;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.metrics = metrics;
    }

    @Scheduled(fixedDelayString = "${flowpilot.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {

        List<OutboxEvent> events = claimService.claimEvents();

        for (OutboxEvent event : events) {
            publish(event);
        }
    }

    private void publish(OutboxEvent event) {

        try {
            kafkaTemplate.send(
                    topic,
                    event.getAggregateId(),
                    event.getPayload()
            ).get(15, TimeUnit.SECONDS);

            statusService.markPublished(event.getId());
            metrics.counter("flowpilot.outbox.published").increment();

            log.info(
                    "Published outbox event {} to Kafka topic {}",
                    event.getId(),
                    topic
            );

        } catch (Exception exception) {

            metrics.counter("flowpilot.outbox.publish.failures").increment();

            String errorMessage = exception.getMessage();

            if (errorMessage == null || errorMessage.isBlank()) {
                errorMessage = exception.getClass().getSimpleName();
            }

            log.error(
                    "Failed to publish outbox event {}: {}",
                    event.getId(),
                    errorMessage,
                    exception
            );

            try {
                statusService.markFailed(
                        event.getId(),
                        errorMessage
                );
            } catch (Exception statusException) {
                log.error(
                        "Could not update status for outbox event {}",
                        event.getId(),
                        statusException
                );
            }
        }
    }
}