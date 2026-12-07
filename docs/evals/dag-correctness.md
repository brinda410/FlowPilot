| Scenario | Input | Result |
|---|---|---|
| Dependency pointing into another workflow | 1 graph | Rejected |
| Random DAGs (1-300 tasks) | 2,000 graphs, 303,723 tasks, 785,139 dependencies | **100%** valid orderings; **2000/2000** use the minimum number of levels |
| Graphs with an injected cycle (incl. self-loops) | 1,000 graphs | **1000/1000** rejected |
