| Failure scenario | Load | Result |
|---|---|---|
| 4 publishers claim concurrently (row locks) | 300 events | **300 claimed once each, 0 claimed twice** |
| Same Kafka message delivered 3 times | 1 workflow, 3 tasks | Executed **once**: each task invoked exactly 1 time |
| Kafka down for 3 publish cycles, then recovers | 200 events | 600 failed sends retried; **200/200 delivered, 0 lost, 0 duplicates** |
| Retry delays after each failure | 1 event | 4 s, 8 s, 16 s, 32 s, 64 s, 128 s, 256 s, 256 s, 256 s, then parked |
| Publisher crashes after claiming a batch | 20 events | Untouched while the 60 s lease holds, then recovered: **20/20 delivered** |
| Kafka rejects one event forever | 1 event | Retried 10 times with backoff, then parked as FAILED (no endless retry loop) |
