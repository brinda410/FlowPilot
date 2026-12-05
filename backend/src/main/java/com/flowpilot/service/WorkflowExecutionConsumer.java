package com.flowpilot.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class WorkflowExecutionConsumer {

    private static final Logger logger =
            LoggerFactory.getLogger(WorkflowExecutionConsumer.class);

    private static final Pattern EXECUTION_ID =
            Pattern.compile("\"executionId\"\\s*:\\s*(\\d+)");

    private static final Pattern WORKFLOW_ID =
            Pattern.compile("\"workflowId\"\\s*:\\s*(\\d+)");

    private static final Pattern WORKSPACE_ID =
            Pattern.compile("\"workspaceId\"\\s*:\\s*(\\d+)");

    private final TaskExecutionService taskExecutionService;

    public WorkflowExecutionConsumer(
            TaskExecutionService taskExecutionService) {

        this.taskExecutionService = taskExecutionService;
    }

    @KafkaListener(
            topics = "${flowpilot.kafka.topics.executions:workflow-executions}",
            groupId = "${spring.kafka.consumer.group-id:flowpilot-workflow-workers}"
    )
    public void consume(String payload) {

        logger.info("Received workflow execution event.");

        Long executionId = extractId(payload, EXECUTION_ID, "executionId");
        Long workflowId = extractId(payload, WORKFLOW_ID, "workflowId");
        Long workspaceId = extractId(payload, WORKSPACE_ID, "workspaceId");

        logger.info(
                "Processing execution {} for workflow {}",
                executionId,
                workflowId
        );

        taskExecutionService.executeQueuedWorkflow(
                executionId,
                workflowId,
                workspaceId
        );

        logger.info(
                "Workflow execution event processed: {}",
                executionId
        );
    }

    private Long extractId(
            String payload,
            Pattern pattern,
            String fieldName) {

        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException(
                    "Kafka execution event payload is empty.");
        }

        Matcher matcher = pattern.matcher(payload);

        if (!matcher.find()) {
            throw new IllegalArgumentException(
                    "Missing field in Kafka event: " + fieldName);
        }

        try {

            long value = Long.parseLong(matcher.group(1));

            if (value <= 0) {
                throw new IllegalArgumentException(
                        "Invalid identifier: " + fieldName);
            }

            return value;

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    "Invalid identifier: " + fieldName,
                    exception
            );
        }
    }
}