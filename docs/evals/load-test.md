| Metric | Value |
|---|---:|
| Workflows submitted | 200 (20 concurrent clients x 10) |
| Tasks executed | 800 |
| Kafka deliveries | 400 (every message delivered twice) |
| Workflows completed | **200 / 200** |
| Tasks run more than once | **0** |
| Throughput (submit to last completion) | 105 workflows/s (420 tasks/s) |
| End-to-end latency p50 (submit to COMPLETED) | 1117 ms |
| End-to-end latency p95 | 1612 ms |
| End-to-end latency max | 1637 ms |

**Bug this eval found:** the first run reported 228 tasks executed twice.
Two concurrent deliveries of the same message both read the execution as
QUEUED before either saved RUNNING (check-then-act race). The fix is an
atomic `UPDATE ... SET status = RUNNING WHERE id = ? AND status = QUEUED`
in `WorkflowExecutionRepository.claimQueued`; only the delivery that
updates one row runs the plan. After the fix: 0 duplicates.
