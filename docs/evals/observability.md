Two workflows run: one with a task that fails twice then succeeds (`maxRetries = 2`) followed by a
normal task, and one with a task that always fails (`maxRetries = 1`). The eval reads the
Micrometer registry that `/actuator/prometheus` exports and checks that each metric moved by exactly
the expected amount.

| Metric | Expected | Measured | Result |
|---|---:|---:|---|
| `flowpilot.task.retries{type=SIMULATED}` | 3 | 3 | Pass |
| `flowpilot.task.failed.attempts{type=SIMULATED}` | 4 | 4 | Pass |
| `flowpilot.task.duration{status=completed}` samples | 2 | 2 | Pass |
| `flowpilot.task.duration{status=failed}` samples | 1 | 1 | Pass |
| `flowpilot.workflow.executions{status=completed}` | 1 | 1 | Pass |
| `flowpilot.workflow.executions{status=failed}` | 1 | 1 | Pass |
| `flowpilot.workflow.duration` samples | 2 | 2 | Pass |
| `flowpilot.outbox.backlog` / `flowpilot.outbox.parked` gauges | registered | registered | Pass |
