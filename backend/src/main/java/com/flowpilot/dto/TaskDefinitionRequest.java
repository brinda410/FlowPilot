package com.flowpilot.dto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.flowpilot.model.TaskType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class TaskDefinitionRequest {

    @NotBlank(message = "Task key is required")
    @Size(max = 100, message = "Task key cannot exceed 100 characters")
    @Pattern(
        regexp = "^[a-zA-Z0-9_-]+$",
        message = "Task key can contain only letters, numbers, underscores and hyphens"
    )
    private String key;

    @NotBlank(message = "Task name is required")
    @Size(max = 150, message = "Task name cannot exceed 150 characters")
    private String name;

    @Size(max = 1000, message = "Task description cannot exceed 1000 characters")
    private String description;

    @NotNull(message = "Dependencies cannot be null")
    private List<@NotBlank String> dependsOn = new ArrayList<>();

    @Min(value = 0, message = "Maximum retries cannot be negative")
    @Max(value = 10, message = "Maximum retries cannot exceed 10")
    private int maxRetries = 2;

    @NotNull(message = "Task type cannot be null")
    private TaskType type = TaskType.SIMULATED;

    private Map<String, Object> config = new LinkedHashMap<>();

    public TaskDefinitionRequest() {
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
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

    public List<String> getDependsOn() {
        return dependsOn;
    }

    public void setDependsOn(List<String> dependsOn) {
        this.dependsOn = dependsOn;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public TaskType getType() {
        return type;
    }

    public void setType(TaskType type) {
        this.type = type;
    }

    public Map<String, Object> getConfig() {
        return config;
    }

    public void setConfig(Map<String, Object> config) {
        this.config = config;
    }
}