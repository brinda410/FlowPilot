Delay formula: `d = min(max, base * 2^(attempt-1))`, then a uniform random delay in `[d/2, d]`
("equal jitter"). The eval uses base = 20 ms and max = 160 ms (production defaults: 500 ms and 10 s).

**Delay bounds (10,000 samples per attempt)**

| Retry | Allowed window | Observed range | Result |
|---:|---|---|---|
| 1 | [10, 20] ms | 10 to 20 ms | Pass |
| 2 | [20, 40] ms | 20 to 40 ms | Pass |
| 3 | [40, 80] ms | 40 to 80 ms | Pass |
| 4 | [80, 160] ms | 80 to 160 ms | Pass |
| 5 | [80, 160] ms | 80 to 160 ms | Pass |
| 6 | [80, 160] ms | 80 to 160 ms | Pass |

**Real gaps between attempts** (task fails 3 times, `maxRetries = 3`)

| Attempts | Expected | Measured | Result |
|---|---|---:|---|
| 1 -> 2 | >= 10 ms | 13 ms | Pass |
| 2 -> 3 | >= 20 ms | 27 ms | Pass |
| 3 -> 4 | >= 40 ms | 54 ms | Pass |

Jitter spreads retries from many workers so they do not hit a failing dependency at the same instant,
and the cap keeps a long retry chain from stalling a workflow.
