-- Workflow task configuration
ALTER TABLE workflow_tasks
    ADD COLUMN task_type VARCHAR(40) NOT NULL DEFAULT 'SIMULATED';

ALTER TABLE workflow_tasks
    ADD COLUMN task_config TEXT;

-- Immutable execution-time task snapshots
ALTER TABLE task_executions
    ADD COLUMN task_type VARCHAR(40) NOT NULL DEFAULT 'SIMULATED';

ALTER TABLE task_executions
    ADD COLUMN task_config TEXT;

ALTER TABLE task_executions
    ADD COLUMN task_description VARCHAR(1000);

ALTER TABLE task_executions
    ADD COLUMN max_retries INTEGER NOT NULL DEFAULT 2;

-- Store task execution output
ALTER TABLE task_executions
    ADD COLUMN output TEXT;