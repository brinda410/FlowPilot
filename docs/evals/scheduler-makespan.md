| Workflow shape | Tasks | Critical path (theoretical best) | Old level-by-level scheduler | Dependency-driven scheduler | vs old |
|---|---:|---:|---:|---:|---:|
| Random 40-task DAG (20-200 ms tasks, seed 7) | 40 | 1,345 ms | 1,541 ms | **1,397 ms** | 9% faster |
| 4-step chain beside one slow task, then a join | 6 | 450 ms | 750 ms | **468 ms** | 38% faster |
| Two uneven branches (slow then fast, fast then slow) | 4 | 450 ms | 800 ms | **463 ms** | 42% faster |
