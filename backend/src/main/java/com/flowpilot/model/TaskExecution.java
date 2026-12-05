package com.flowpilot.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "task_executions",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_execution_task_key",
            columnNames = {
                "workflow_execution_id",
                "task_key"
            }
        )
    }
)
public class TaskExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_execution_id", nullable = false)
    private WorkflowExecution workflowExecution;

    @Column(name = "task_key", nullable = false, length = 100)
    private String taskKey;

    @Column(name = "task_name", nullable = false, length = 150)
    private String taskName;

    @Column(name = "task_description", length = 1000)
    private String taskDescription;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", nullable = false, length = 40)
    private TaskType type = TaskType.SIMULATED;

    @Column(name = "task_config", columnDefinition = "TEXT")
    private String config;

    @Column(name = "max_retries", nullable = false)
    private int maxRetries = 2;

    @Column(name = "output", columnDefinition = "TEXT")
    private String output;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 255)
    private TaskStatus status = TaskStatus.PENDING;

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    public TaskExecution() {
    }

    public TaskExecution(String taskKey, String taskName) {
        this(taskKey, taskName, null, TaskType.SIMULATED, null, 2);
    }

    public TaskExecution(
            String taskKey,
            String taskName,
            TaskType type,
            String config) {

        this(taskKey, taskName, null, type, config, 2);
    }

    public TaskExecution(
            String taskKey,
            String taskName,
            String taskDescription,
            TaskType type,
            String config,
            int maxRetries) {

        this.taskKey = taskKey;
        this.taskName = taskName;
        this.taskDescription = taskDescription;
        this.type = type != null ? type : TaskType.SIMULATED;
        this.config = config;
        setMaxRetries(maxRetries);
        this.status = TaskStatus.PENDING;
    }

    @PrePersist
    protected void onCreate() {

        if (status == null) {
            status = TaskStatus.PENDING;
        }

        if (type == null) {
            type = TaskType.SIMULATED;
        }
    }

    public Long getId() {
        return id;
    }

    public WorkflowExecution getWorkflowExecution() {
        return workflowExecution;
    }

    public void setWorkflowExecution(WorkflowExecution workflowExecution) {
        this.workflowExecution = workflowExecution;
    }

    public String getTaskKey() {
        return taskKey;
    }

    public void setTaskKey(String taskKey) {
        this.taskKey = taskKey;
    }

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getTaskDescription() {
        return taskDescription;
    }

    public void setTaskDescription(String taskDescription) {
        this.taskDescription = taskDescription;
    }

    public TaskType getType() {
        return type;
    }

    public void setType(TaskType type) {
        if (type == null) {
            throw new IllegalArgumentException("Task type cannot be null.");
        }
        this.type = type;
    }

    public String getConfig() {
        return config;
    }

    public void setConfig(String config) {
        this.config = config;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        if (maxRetries < 0 || maxRetries > 10) {
            throw new IllegalArgumentException(
                    "Max retries must be between 0 and 10."
            );
        }
        this.maxRetries = maxRetries;
    }

    public String getOutput() {
        return output;
    }

    public void setOutput(String output) {
        this.output = output;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        if (retryCount < 0) {
            throw new IllegalArgumentException(
                    "Retry count cannot be negative."
            );
        }
        this.retryCount = retryCount;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}