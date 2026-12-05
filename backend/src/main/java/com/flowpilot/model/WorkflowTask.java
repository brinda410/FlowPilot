package com.flowpilot.model;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "workflow_tasks",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_workflow_task_key",
            columnNames = {"workflow_id", "task_key"}
        )
    }
)
public class WorkflowTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_key", nullable = false, length = 100)
    private String taskKey;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", nullable = false, length = 40)
    private TaskType type = TaskType.SIMULATED;

    @Column(name = "task_config", columnDefinition = "TEXT")
    private String config;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 255)
    private TaskStatus status = TaskStatus.PENDING;

    @Column(name = "max_retries", nullable = false)
    private int maxRetries = 2;

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "execution_order", nullable = false)
    private int executionOrder;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_id", nullable = false)
    private Workflow workflow;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "task_dependencies",
        joinColumns = @JoinColumn(name = "task_id"),
        inverseJoinColumns = @JoinColumn(name = "dependency_id")
    )
    private Set<WorkflowTask> dependencies = new HashSet<>();

    public WorkflowTask() {
    }

    public WorkflowTask(
            String taskKey,
            String name,
            String description,
            int executionOrder) {
        this.taskKey = taskKey;
        this.name = name;
        this.description = description;
        this.executionOrder = executionOrder;
    }

    public Long getId() {
        return id;
    }

    public String getTaskKey() {
        return taskKey;
    }

    public void setTaskKey(String taskKey) {
        this.taskKey = taskKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public TaskType getType() {
        return type;
    }

    public void setType(TaskType type) {
        if (type == null) {
            throw new IllegalArgumentException(
                "Task type cannot be null."
            );
        }
        this.type = type;
    }

    public String getConfig() {
        return config;
    }

    public void setConfig(String config) {
        this.config = config;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        if (maxRetries < 0 || maxRetries > 10) {
            throw new IllegalArgumentException(
                "Maximum retries must be between 0 and 10."
            );
        }
        this.maxRetries = maxRetries;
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

    public int getExecutionOrder() {
        return executionOrder;
    }

    public void setExecutionOrder(int executionOrder) {
        this.executionOrder = executionOrder;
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

    public Workflow getWorkflow() {
        return workflow;
    }

    public void setWorkflow(Workflow workflow) {
        this.workflow = workflow;
    }

    public Set<WorkflowTask> getDependencies() {
        return dependencies;
    }

    public void setDependencies(Set<WorkflowTask> dependencies) {
        this.dependencies = dependencies != null
            ? new HashSet<>(dependencies)
            : new HashSet<>();
    }

    public void addDependency(WorkflowTask dependency) {
        if (dependency == null) {
            throw new IllegalArgumentException(
                "Dependency cannot be null."
            );
        }

        if (dependency == this) {
            throw new IllegalArgumentException(
                "A task cannot depend on itself."
            );
        }

        dependencies.add(dependency);
    }

    public void removeDependency(WorkflowTask dependency) {
        dependencies.remove(dependency);
    }
}