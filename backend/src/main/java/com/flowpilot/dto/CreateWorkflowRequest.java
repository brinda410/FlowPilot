package com.flowpilot.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public class CreateWorkflowRequest {

    @NotBlank(message = "Workflow name is required")
    @Size(max = 150, message = "Workflow name cannot exceed 150 characters")
    private String name;

    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    private String description;

    @NotEmpty(message = "A workflow must contain at least one task")
    @Valid
    private List<TaskDefinitionRequest> tasks;

    public CreateWorkflowRequest() {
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

    public List<TaskDefinitionRequest> getTasks() {
        return tasks;
    }

    public void setTasks(List<TaskDefinitionRequest> tasks) {
        this.tasks = tasks;
    }
}
