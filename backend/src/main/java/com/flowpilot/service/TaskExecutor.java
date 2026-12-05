package com.flowpilot.service;

import com.flowpilot.model.TaskType;
import com.flowpilot.model.WorkflowTask;

public interface TaskExecutor {

    boolean supports(TaskType type);

    String execute(WorkflowTask task) throws Exception;
}