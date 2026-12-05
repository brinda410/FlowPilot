ALTER TABLE workflows
ADD COLUMN deleted_at TIMESTAMP;

CREATE INDEX idx_workflow_workspace_active
ON workflows(workspace_id, deleted_at, created_at DESC);