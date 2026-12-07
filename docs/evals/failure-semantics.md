| Scenario | Expected behaviour | Result |
|---|---|---|
| Task fails 3 times, `maxRetries = 2` | Stops after exactly 3 attempts, workflow FAILED | Pass |
| Middle task fails permanently | Upstream COMPLETED, parallel sibling COMPLETED, failed task FAILED, downstream SKIPPED and never invoked, error recorded | Pass |
| Task fails twice, `maxRetries = 2` | Succeeds on attempt 3, workflow COMPLETED, retryCount = 2 | Pass |
