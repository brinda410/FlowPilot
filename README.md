<div align="center">

# FlowPilot

**Distributed workflow orchestration: define tasks as a DAG, run them in parallel, survive failures.**

[![CI](https://github.com/brinda410/FlowPilot/actions/workflows/ci.yml/badge.svg)](https://github.com/brinda410/FlowPilot/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![Kafka](https://img.shields.io/badge/Apache%20Kafka-outbox-231F20?logo=apachekafka)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Flyway-4169E1?logo=postgresql&logoColor=white)
![React](https://img.shields.io/badge/React-Vite-61DAFB?logo=react&logoColor=black)
![License](https://img.shields.io/badge/license-MIT-blue)

### [Live demo → flowpilot-1-f7ki.onrender.com](https://flowpilot-1-f7ki.onrender.com)

<sub>Free-tier hosting: the first request after a quiet period can take ~30–50 s.</sub>

</div>

---

## Contents

- [What it does](#what-it-does)
- [Screenshots](#screenshots)
- [Architecture](#architecture)
- [Evaluation](#evaluation)
- [How it works](#how-it-works)
- [Run it locally](#run-it-locally)
- [Deployment](#deployment)
- [Project structure](#project-structure)
- [Limitations and roadmap](#limitations-and-roadmap)

---

## What it does

FlowPilot runs multi-step processes such as onboarding, order processing or data pipelines. You describe them as tasks with dependencies, and it works out what can run in parallel. Execution happens in the background, behind Kafka, and every attempt, retry and failure is recorded.

- **DAG scheduling.** Kahn's algorithm groups tasks into levels. Tasks in the same level run concurrently, and cycles are rejected before anything runs.
- **Reliable hand-off.** An API request writes the execution *and* an outbox event in one database transaction, and a publisher relays it to Kafka. A crash or broker outage can't lose a run.
- **Exactly-once effect.** Kafka delivers at least once, so the consumer checks the execution's state before running. Duplicate messages are ignored.
- **Retries and failure propagation.** Each task has its own retry budget (0–10). When a task fails for good, everything downstream is marked SKIPPED and never runs.
- **Task types.** `SIMULATED` (with `FAIL:` for failure drills) and `HTTP_REQUEST` (GET/POST/PUT/PATCH/DELETE with headers, JSON body and timeout).
- **Multi-tenant security.** JWT auth, BCrypt, and workspace-scoped queries everywhere. Cross-workspace access is covered by integration tests.
- **Distributed lock.** A Redis/Valkey lock stops two workers running the same workflow at once.
- **Dashboard.** Build workflows, run them, and inspect per-task status, retries, output and history.

---

## Screenshots

| Dashboard | Workflow builder |
|---|---|
| <img src="https://github.com/user-attachments/assets/7d2cca94-83f5-448c-b6b6-1fa403b973d9" alt="Dashboard" /> | <img src="https://github.com/user-attachments/assets/933393b4-0b0a-44f4-93cb-bac51b42ab3d" alt="Workflow management" /> |

| Successful run | Failed run with skipped tasks |
|---|---|
| <img src="https://github.com/user-attachments/assets/6e9086f5-fed6-4e00-b8d0-928d7be54af4" alt="Successful execution" /> | <img src="https://github.com/user-attachments/assets/d5fb5ea5-7138-4613-aa1b-8f8bb24b2306" alt="Failed execution" /> |

<details>
<summary><b>More screenshots</b></summary>

| | |
|---|---|
| <img src="https://github.com/user-attachments/assets/0701704a-fd1e-4c71-873f-023a0cdc250d" alt="Sign in" /> | <img src="https://github.com/user-attachments/assets/628bdadf-b629-4b73-899d-f6a70f28fa9d" alt="Dashboard stats" /> |
| <img src="https://github.com/user-attachments/assets/0fc0989e-6528-4de3-bf43-87f01d991adf" alt="Task configuration" /> | <img src="https://github.com/user-attachments/assets/816de9b0-081b-47d5-9fc7-b881f40363e9" alt="Task dependencies" /> |
| <img src="https://github.com/user-attachments/assets/e1942296-80a8-44a0-abda-ec52f844e9ba" alt="Execution details" /> | <img src="https://github.com/user-attachments/assets/434549b1-d514-44eb-84c7-89c6ee57aa89" alt="Retry details" /> |
| <img src="https://github.com/user-attachments/assets/5beed0ca-eaec-41a9-a727-5b57ee62c1c7" alt="Failure propagation" /> | <img src="https://github.com/user-attachments/assets/cc054549-9ace-4c99-9b85-23693f3405d8" alt="Execution history" /> |
| <img src="https://github.com/user-attachments/assets/5cc7ff76-4c15-4c85-8e70-464129ac85f3" alt="Task monitor" /> | |

</details>

---

## Architecture

```mermaid
flowchart LR
    UI["React dashboard"] -- "REST + JWT" --> API

    subgraph APP["Spring Boot 4 (Java 21)"]
        API["Workflow API"] -->|"1 transaction"| TX[("PostgreSQL<br/>workflows · executions<br/>outbox_events")]
        PUB["Outbox publisher<br/>(polls every 1 s)"] -->|"claim with row lock"| TX
        CON["Kafka consumer<br/>(idempotent)"] --> ENG["DAG engine<br/>+ worker pool"]
        ENG --> TX
        ENG --> EXE["Task executors<br/>SIMULATED · HTTP_REQUEST"]
    end

    PUB -->|"workflow-executions"| K[["Apache Kafka"]]
    K --> CON
    ENG <-->|"per-workflow lock"| R[("Valkey / Redis")]
```

<details>
<summary><b>Original diagrams</b></summary>

<img src="https://github.com/user-attachments/assets/f70d721c-dc9f-4db5-8876-dd0d80779c4e" alt="System architecture" />
<img src="https://github.com/user-attachments/assets/4d0e1c8b-03fe-4f2d-bff9-0814a6bbbb46" alt="DAG scheduling" />

</details>

---

## Evaluation

FlowPilot has an evaluation suite that measures correctness under failure as well as speed. It runs real Spring services against a real database, with Kafka replaced by a controllable mock, so failures can be injected on demand. **It runs in CI on every push**, and each run writes its report to `backend/target/eval-results/`.

```bash
cd backend && ./mvnw test      # 27 tests: 12 unit/integration + 15 evals
```

### 1. DAG scheduler correctness (property-based, fixed seed)

| Scenario | Input | Result |
|---|---|---|
| Dependency pointing into another workflow | 1 graph | Rejected |
| Random DAGs (1-300 tasks) | 2,000 graphs, 303,723 tasks, 785,139 dependencies | **100%** valid orderings; **2000/2000** use the minimum number of levels |
| Graphs with an injected cycle (incl. self-loops) | 1,000 graphs | **1000/1000** rejected |

Every random graph is checked for four properties. Each task is scheduled exactly once, every dependency runs in an earlier level, tasks in the same level are independent, and the number of levels equals the critical path, so no stage is wasted.

### 2. Delivery guarantees under failure (transactional outbox + Kafka)

| Failure scenario | Load | Result |
|---|---|---|
| 4 publishers claim concurrently (row locks) | 300 events | **300 claimed once each, 0 claimed twice** |
| Same Kafka message delivered 3 times | 1 workflow, 3 tasks | Executed **once**: each task invoked exactly 1 time |
| Kafka down for 3 publish cycles, then recovers | 200 events | 600 failed sends retried; **200/200 delivered, 0 lost, 0 duplicates** |
| Retry delays after each failure | 1 event | 4 s, 8 s, 16 s, 32 s, 64 s, 128 s, 256 s, 256 s, 256 s, then parked |
| Publisher crashes after claiming a batch | 20 events | Untouched while the 60 s lease holds, then recovered: **20/20 delivered** |
| Kafka rejects one event forever | 1 event | Retried 10 times with backoff, then parked as FAILED (no endless retry loop) |

Together these give **at-least-once delivery with an idempotent consumer**, which means every requested run executes exactly once. That holds through broker outages, publisher crashes and duplicate messages.

### 3. Execution semantics

| Scenario | Expected behaviour | Result |
|---|---|---|
| Task fails 3 times, `maxRetries = 2` | Stops after exactly 3 attempts, workflow FAILED | Pass |
| Middle task fails permanently | Upstream COMPLETED, parallel sibling COMPLETED, failed task FAILED, downstream SKIPPED and never invoked, error recorded | Pass |
| Task fails twice, `maxRetries = 2` | Succeeds on attempt 3, workflow COMPLETED, retryCount = 2 | Pass |

### 4. Parallel speed-up, and a bug the eval found

Eight independent tasks that each wait 200 ms should take about 200 ms in total, not 1,600 ms. The first measurement showed FlowPilot stuck at about **3×**:

| Independent tasks | Before | After fix |
|---:|---:|---:|
| 8 | 517 ms (3.1×) | **251 ms (6.4×)** |
| 16 | 962 ms (3.3×) | **453 ms (7.1×)** |

**Root cause:** the worker pool was configured as core 4 / max 8 / queue 100. A Java `ThreadPoolExecutor` only adds threads beyond the core size once the queue is *full*, so the 8-thread max was never used. **Fix:** set core and max to the same size (now configurable with `flowpilot.executor.pool-size`, default 8) and let idle threads time out. The remaining gap from the ideal 8× is the fixed per-run cost below.

<details>
<summary>Full table after the fix</summary>

| Independent tasks (200 ms each) | If run one by one | FlowPilot wall time | Speed-up |
|---:|---:|---:|---:|
| 1 | 200 ms | 214 ms | 0.9x |
| 2 | 400 ms | 217 ms | 1.8x |
| 4 | 800 ms | 227 ms | 3.5x |
| 8 | 1,600 ms | 251 ms | 6.4x |
| 16 | 3,200 ms | 453 ms | 7.1x |

</details>

### 5. Overhead and scale

| Metric (4-task diamond, zero-work tasks, 60 runs) | Value |
|---|---:|
| End-to-end latency p50 (create + plan + execute + persist + read history) | 15 ms |
| End-to-end latency p95 | 21 ms |
| Sequential throughput, one client | 65 workflows/s (260 tasks/s) |

| Graph size | Time to compute the execution plan (p50 of 7) |
|---|---:|
| 1,000 tasks / 3,981 edges | 0.55 ms |
| 10,000 tasks / 39,951 edges | 7.97 ms |
| 50,000 tasks / 199,984 edges | 72 ms |

Measured on a 4-core Intel Xeon @ 2.3 GHz, Java 21, with the H2 in-memory database used in tests. Absolute numbers on PostgreSQL will be higher. The point is that orchestration overhead stays in milliseconds, and planning even a 50,000-task graph takes well under a second.

---

## How it works

### Execution lifecycle

```mermaid
sequenceDiagram
    participant U as Dashboard
    participant A as API
    participant DB as PostgreSQL
    participant P as Outbox publisher
    participant K as Kafka
    participant W as Worker

    U->>A: POST /api/workflows/{id}/execute
    A->>DB: BEGIN: execution(QUEUED) + task snapshots + outbox_event: COMMIT
    A-->>U: 202 Accepted
    loop every second
        P->>DB: claim pending events (FOR UPDATE, 60 s lease)
        P->>K: publish
        P->>DB: mark PUBLISHED (or schedule retry with backoff)
    end
    K->>W: execution event (at least once)
    W->>W: acquire Valkey lock
    W->>DB: status still QUEUED? else ignore duplicate
    W->>W: run DAG level by level, tasks in parallel, retries per task
    W->>DB: record each task, skip downstream of failures, finish
```

### Reliability mechanisms

| Mechanism | Protects against |
|---|---|
| Transactional outbox | Losing a run when the app crashes between "save" and "publish" |
| Row-locked claim + 60 s lease | Two publishers sending the same event; a crashed publisher stranding events |
| Exponential backoff (4 s → 256 s), parked after 10 attempts | Hammering a down broker; poison events retrying forever |
| Idempotent consumer (state check) | Kafka redelivery running a workflow twice |
| Valkey lock per workflow | Two workers executing the same workflow concurrently |
| Task snapshots per execution | Editing a workflow while it runs changing what executes |
| Flyway migrations + `ddl-auto=validate` | Schema drift between code and database |

---

## Run it locally

**Prerequisites:** Java 21, Node.js 20+, Docker (for PostgreSQL, Kafka and Valkey).

```bash
git clone https://github.com/brinda410/FlowPilot.git
cd FlowPilot
docker compose up -d                      # PostgreSQL, Kafka, Valkey

cd backend
export APP_JWT_SECRET=$(openssl rand -base64 48)
./mvnw spring-boot:run                    # http://localhost:8080

cd ../frontend
npm install
npm run dev                               # http://localhost:5173
```

On Windows PowerShell, use `.\mvnw.cmd` and set the secret with `$env:APP_JWT_SECRET = "<base64 secret>"`.

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local Docker Postgres | Database |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka |
| `APP_JWT_SECRET` | none (required) | Base64 JWT signing key, ≥ 32 bytes |
| `SPRING_DATA_REDIS_HOST` / `_PORT` / `_PASSWORD` / `_SSL_ENABLED` | `localhost:6379` | Valkey/Redis lock |
| `FLOWPILOT_EXECUTOR_POOL_SIZE` | `8` | Parallel tasks per level |
| `VITE_API_URL` (frontend) | `http://localhost:8080` in dev | Backend URL |

See [`backend/.env.example`](backend/.env.example).

---

## Deployment

| Component | Provider (free tiers) |
|---|---|
| Frontend | Render static site: [flowpilot-1-f7ki.onrender.com](https://flowpilot-1-f7ki.onrender.com) |
| Backend | Render (Docker): [flowpilot-zd8v.onrender.com](https://flowpilot-zd8v.onrender.com) |
| PostgreSQL | Render |
| Kafka and Valkey | Aiven |

The backend image is a multi-stage Docker build: Maven + JDK 21 to build, JRE 21 to run.

---

## Project structure

```text
FlowPilot/
├── backend/
│   └── src/
│       ├── main/java/com/flowpilot/
│       │   ├── auth/            # register / login, JWT
│       │   ├── config/          # security, worker pool, Jackson
│       │   ├── controller/      # REST endpoints
│       │   ├── dto/
│       │   ├── model/           # Workflow, WorkflowTask, WorkflowExecution, TaskExecution, OutboxEvent, …
│       │   ├── repository/
│       │   └── service/         # DAG engine, execution, outbox publisher, Kafka consumer, Redis lock
│       ├── main/resources/db/migration/   # Flyway V1–V4
│       └── test/java/com/flowpilot/
│           ├── service/         # unit + integration tests
│           └── eval/            # evaluation suite (DAG, outbox, engine)
├── frontend/                    # React + Vite dashboard
├── docs/evals/                  # latest evaluation reports
├── docker-compose.yml           # Postgres, Kafka (KRaft), Valkey
└── .github/workflows/ci.yml
```

---

## Limitations and roadmap

- **Level barriers.** A task waits for its whole level to finish, not just its own dependencies. A ready-queue scheduler would start each task as soon as its parents finish, which shortens runs where branches have uneven durations.
- **Lock lease** defaults to 24 h. A shorter lease with heartbeats would free a workflow faster if a worker dies mid-run.
- **No backoff between task retries.** Retries run immediately. Exponential backoff with jitter would be kinder to flaky HTTP endpoints.
- `Dashboard.jsx` is about 2,700 lines and should be split into components.
- Planned: cron-style scheduled workflows, a DAG visualiser, and OpenTelemetry tracing.

---

## License

[MIT](LICENSE) © Brindashree R
