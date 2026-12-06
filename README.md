# FlowPilot
### Distributed Workflow Orchestration and Productivity Platform

<p>
  <strong>Design. Orchestrate. Execute. Monitor.</strong>
</p>

<p>
  <a href="https://flowpilot-1-f7ki.onrender.com">Live Application</a> ·
  <a href="https://flowpilot-zd8v.onrender.com">Backend API</a> ·
  <a href="https://github.com/brinda410/FlowPilot">GitHub Repository</a>
</p>

<p>
  <img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" />
  <img src="https://img.shields.io/badge/Spring%20Boot-4.2.0-brightgreen?logo=springboot" />
  <img src="https://img.shields.io/badge/React-Vite-blue?logo=react" />
  <img src="https://img.shields.io/badge/PostgreSQL-Database-316192?logo=postgresql" />
  <img src="https://img.shields.io/badge/Apache%20Kafka-Messaging-231F20?logo=apachekafka" />
  <img src="https://img.shields.io/badge/Docker-Containerization-2496ED?logo=docker" />
</p>

---

## 1. Overview

FlowPilot is a distributed workflow orchestration platform designed to automate, coordinate, and monitor multi-step business processes.

The platform enables users to create workflows consisting of individual tasks, define dependencies, execute independent tasks concurrently, and monitor execution outcomes through a centralized dashboard.

Built using Java 21 and Spring Boot, FlowPilot follows an event-driven architecture that separates workflow submission from background execution using Apache Kafka.

The platform incorporates PostgreSQL for persistent storage, Aiven Valkey for distributed coordination, and a React-based frontend for workflow management and execution monitoring.

It demonstrates practical implementation of distributed systems, asynchronous processing, DAG-based scheduling, concurrency, retry mechanisms, and failure handling.

## 2. Live Deployment

| Component | URL |
|---|---|
| Frontend Application | https://flowpilot-1-f7ki.onrender.com |
| Backend Service | https://flowpilot-zd8v.onrender.com |
| Source Code | https://github.com/brinda410/FlowPilot |

The application is deployed using Render, with managed PostgreSQL, Apache Kafka, and Valkey infrastructure.

**Getting started:** Open the live frontend, register an account, log in, and access the FlowPilot dashboard.

---

## 3. Application Screenshots

The following sections are reserved for actual application screenshots. Replace each placeholder with the corresponding screenshot.

### 3.1 Authentication

<img width="959" height="562" alt="Screenshot 2026-12-06 110141" src="https://github.com/user-attachments/assets/0701704a-fd1e-4c71-873f-023a0cdc250d" />

### 3.2 Dashboard

<img width="959" height="563" alt="Screenshot 2026-12-06 110209" src="https://github.com/user-attachments/assets/7d2cca94-83f5-448c-b6b6-1fa403b973d9" />
<img width="959" height="564" alt="Screenshot 2026-12-06 110943" src="https://github.com/user-attachments/assets/628bdadf-b629-4b73-899d-f6a70f28fa9d" />


### 3.3 Workflow Management
<img width="959" height="563" alt="Screenshot 2026-12-06 111155" src="https://github.com/user-attachments/assets/933393b4-0b0a-44f4-93cb-bac51b42ab3d" />


### 3.4 Task Configuration

<img width="959" height="564" alt="Screenshot 2026-12-06 110943" src="https://github.com/user-attachments/assets/0fc0989e-6528-4de3-bf43-87f01d991adf" />
<img width="959" height="563" alt="Screenshot 2026-12-06 111117" src="https://github.com/user-attachments/assets/816de9b0-081b-47d5-9fc7-b881f40363e9" />


### 3.5 Successful Workflow Execution

<img width="959" height="563" alt="Screenshot 2026-12-06 120511" src="https://github.com/user-attachments/assets/6e9086f5-fed6-4e00-b8d0-928d7be54af4" />
<img width="959" height="567" alt="Screenshot 2026-12-06 120611" src="https://github.com/user-attachments/assets/e1942296-80a8-44a0-abda-ec52f844e9ba" />

### 3.6 Failed Workflow Execution
<img width="959" height="565" alt="Screenshot 2026-12-06 122828" src="https://github.com/user-attachments/assets/d5fb5ea5-7138-4613-aa1b-8f8bb24b2306" />
<img width="955" height="565" alt="Screenshot 2026-12-06 123000" src="https://github.com/user-attachments/assets/434549b1-d514-44eb-84c7-89c6ee57aa89" />
<img width="959" height="565" alt="Screenshot 2026-12-06 123006" src="https://github.com/user-attachments/assets/5beed0ca-eaec-41a9-a727-5b57ee62c1c7" />


### 3.7 Execution History
<img width="959" height="565" alt="Screenshot 2026-12-06 122828" src="https://github.com/user-attachments/assets/cc054549-9ace-4c99-9b85-23693f3405d8" />


### 3.8 Task Monitor
<img width="956" height="563" alt="Screenshot 2026-12-06 123158" src="https://github.com/user-attachments/assets/5cc7ff76-4c15-4c85-8e70-464129ac85f3" />

## 4. Core Features

### Workflow Management
- Create workflows containing multiple tasks.
- Configure task dependencies.
- Organize multi-step business processes.
- Support sequential and parallel execution.
- DAG-based execution planning.

### Distributed Execution
- Asynchronous workflow execution.
- Kafka-based event-driven processing.
- Background worker execution.
- Separation of API requests and task processing.
- Concurrent execution of independent tasks.

### Task Execution
- Simulated task execution.
- HTTP request task execution.
- GET, POST, PUT, PATCH, and DELETE support.
- Configurable request headers and JSON bodies.
- Configurable request timeouts.

### Reliability and Failure Handling
- Configurable retry attempts.
- Retry tracking.
- Failure propagation.
- Dependency-aware task skipping.
- Execution status persistence.
- Retry and dead-letter Kafka topics.

### Monitoring and Productivity
- Centralized dashboard.
- Workflow execution history.
- Individual task execution details.
- Task status monitoring.
- Execution output visibility.
- Automatic dashboard refresh.

### Authentication and Security
- User registration and login.
- JWT-based authentication.
- BCrypt password hashing.
- Protected REST endpoints.
- Workspace-level data isolation.

---

## 5. Technology Stack

| Category | Technologies |
|---|---|
| Programming Language | Java 21 |
| Backend Framework | Spring Boot 4.2.0 |
| Frontend | React, Vite, JavaScript |
| UI Libraries | Bootstrap, Lucide React |
| API | REST |
| Security | Spring Security, JWT, BCrypt |
| Database | PostgreSQL |
| ORM | Spring Data JPA, Hibernate |
| Database Migrations | Flyway |
| Messaging | Apache Kafka |
| Distributed Cache | Aiven Valkey |
| Build Tool | Maven |
| Containerization | Docker |
| Frontend Hosting | Render |
| Backend Hosting | Render |
| Infrastructure | Render, Aiven |

---

## 6. System Architecture

FlowPilot follows an event-driven distributed architecture.

The frontend communicates with the Spring Boot backend through REST APIs. Workflow requests are validated and persisted before being processed asynchronously through Kafka.

Background consumers receive execution events and coordinate task execution based on dependency relationships.

### Architecture Diagram

```mermaid
flowchart TD
    A[React Frontend] --> B[Spring Boot REST API]
    B --> C[JWT Authentication]
    B --> D[Workflow Service]

    D --> E[(PostgreSQL)]
    D --> F[Outbox Events]

    F --> G[Apache Kafka]
    G --> H[Workflow Workers]

    H --> I[Execution Engine]
    I --> J[Simulated Executor]
    I --> K[HTTP Request Executor]

    H --> L[(Aiven Valkey)]
    H --> E

    E --> M[Execution Status and History]
    M --> A
```

### Workflow Execution Lifecycle

1. A user submits a workflow execution request.
2. The backend validates the workflow and task configuration.
3. Execution information is persisted in PostgreSQL.
4. An outbox event is recorded.
5. The event is published to Kafka.
6. A background consumer receives the execution event.
7. The execution engine evaluates task dependencies.
8. Independent tasks become eligible for concurrent execution.
9. Dependent tasks execute after their prerequisites complete.
10. Failed tasks are retried according to their configuration.
11. Final task and workflow statuses are persisted.
12. The dashboard displays execution progress and results.

---

## 7. Distributed Infrastructure

### 7.1 PostgreSQL

PostgreSQL acts as the primary persistent storage layer.

It stores:
- User and workspace information.
- Workflow definitions.
- Workflow task configurations.
- Workflow execution records.
- Individual task execution records.
- Outbox events.

Flyway manages database schema evolution.

### 7.2 Apache Kafka

Apache Kafka provides asynchronous communication between workflow submission and background execution.

Configured topics:

| Topic | Responsibility |
|---|---|
| `workflow-executions` | Workflow execution events |
| `workflow-execution-retries` | Retry-related events |
| `workflow-execution-dlq` | Dead-letter event handling |

**Consumer Group:**

`flowpilot-workflow-workers`

Kafka decouples the initial API request from the actual workflow processing pipeline.

### 7.3 Aiven Valkey

FlowPilot uses Aiven Valkey, a Redis-compatible distributed data store.

It supports distributed coordination and locking within the execution infrastructure.

The connection uses authenticated SSL connectivity.

### 7.4 Docker

The backend is containerized using a multi-stage Docker build.

- Maven with Java 21 is used for compilation.
- Java 21 JRE is used for application runtime.

This keeps the runtime image separate from the build environment.

---

## 8. Workflow Execution Engine

The execution engine coordinates task scheduling, dependency evaluation, concurrent execution, and execution status management.

### DAG-Based Scheduling

Tasks are connected through dependency relationships.

Example:

```mermaid
flowchart TD
    A[Receive Order] --> B[Validate Customer]
    A --> C[Check Inventory]
    B --> D[Verify Payment]
    C --> E[Prepare Shipment]
    D --> F[Process Order]
    E --> F
    F --> G[Complete Order]
```

The engine determines task eligibility based on dependency completion.

Independent tasks can execute concurrently, while dependent tasks wait for prerequisite tasks.

### Task Executors

**Simulated Task Executor**

Used for controlled task execution and orchestration testing.

Supports:
- Successful execution.
- Controlled failure scenarios.
- Retry testing.
- Dependency failure testing.

**HTTP Request Task Executor**

Executes HTTP requests against external endpoints.

Supported methods:
- GET
- POST
- PUT
- PATCH
- DELETE

Configurable parameters:
- Request URL.
- HTTP method.
- Headers.
- JSON request body.
- Timeout.
- Retry settings.

---

## 9. Example Workflow Scenarios

### 9.1 Employee Onboarding — Success Scenario

A multi-step workflow representing an employee onboarding process.

| Task | Dependency |
|---|---|
| Create Employee Record | None |
| Verify Employee Details | Create Employee Record |
| Generate Employee ID | Verify Employee Details |
| Create Company Email | Generate Employee ID |
| Assign Department | Generate Employee ID |
| Provision System Access | Create Company Email, Assign Department |
| Send Welcome Email | Provision System Access |
| Complete Onboarding | Send Welcome Email |

**Expected Result:** COMPLETED

This scenario demonstrates:
- Sequential execution.
- Parallel task execution.
- Multiple task dependencies.
- Dependency-aware scheduling.

### 9.2 Payment Order Processing — Failure Scenario

A workflow designed to validate retry mechanisms and failure propagation.

| Task | Dependency |
|---|---|
| Receive Order | None |
| Validate Customer | Receive Order |
| Check Inventory | Receive Order |
| Verify Payment | Validate Customer |
| Process Payment | Verify Payment |
| Generate Invoice | Process Payment |
| Update Order Status | Generate Invoice |
| Send Order Confirmation | Update Order Status |

Configure `Process Payment` with the following simulated input:

```text
FAIL: Payment gateway unavailable
```

Set its retry count to 2.

**Expected Result:** FAILED

Expected task outcomes:

| Task | Expected Status |
|---|---|
| Receive Order | COMPLETED |
| Validate Customer | COMPLETED |
| Check Inventory | COMPLETED |
| Verify Payment | COMPLETED |
| Process Payment | FAILED |
| Generate Invoice | SKIPPED |
| Update Order Status | SKIPPED |
| Send Order Confirmation | SKIPPED |

This scenario demonstrates controlled failure, retry attempts, failure propagation, and dependency-aware skipping.

> Both scenarios are simulated business-process examples used to validate orchestration behavior. They do not perform actual HR operations or financial transactions.

---

## 10. Reliability and Execution Controls

| Mechanism | Purpose |
|---|---|
| Kafka | Asynchronous event communication |
| Transactional Outbox | Reliable recording of events with application data |
| Worker Pool | Background task processing |
| DAG Dependencies | Execution order management |
| Parallel Execution | Concurrent independent task processing |
| Retry Mechanism | Reattempt failed tasks |
| Dead-Letter Topic | Dedicated dead-letter event handling |
| Valkey | Distributed coordination and locking |
| PostgreSQL | Persistent execution state |

---

## 11. Database Migration Management

Flyway manages database schema changes.

| Migration | Description |
|---|---|
| V1 | Initial database schema |
| V2 | Outbox event infrastructure |
| V3 | Task types and execution snapshots |
| V4 | Workflow soft deletion |

---

## 12. Project Structure

```text
FlowPilot/
│
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   │   └── com/flowpilot/
│   │   │   │       ├── config/
│   │   │   │       ├── controller/
│   │   │   │       ├── dto/
│   │   │   │       ├── entity/
│   │   │   │       ├── repository/
│   │   │   │       ├── security/
│   │   │   │       ├── service/
│   │   │   │       └── ...
│   │   │   └── resources/
│   │   │       ├── application.properties
│   │   │       └── db/migration/
│   │   └── test/
│   ├── Dockerfile
│   └── pom.xml
│
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   ├── pages/
│   │   ├── App.jsx
│   │   ├── Dashboard.jsx
│   │   └── App.css
│   ├── public/
│   └── package.json
│
├── screenshots/
│   ├── login.png
│   ├── register.png
│   ├── dashboard.png
│   ├── workflows.png
│   ├── task-configuration.png
│   ├── successful-execution.png
│   ├── failed-execution.png
│   ├── execution-details.png
│   ├── execution-history.png
│   ├── task-monitor.png
│   └── settings.png
│
└── README.md
```

*The structure is a high-level representation; exact package and component names may vary.*

---

## 13. Local Development Setup

### Prerequisites

- Java 21
- Node.js and npm
- Docker Desktop
- Git
- PostgreSQL
- Apache Kafka
- Valkey

### Clone Repository

```bash
git clone https://github.com/brinda410/FlowPilot.git
cd FlowPilot
```

### Backend Setup

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Configure the required PostgreSQL, Kafka, Valkey, and JWT environment variables before starting the application.

### Frontend Setup

Open another terminal:

```bash
cd frontend
npm install
npm run dev
```

Open the local URL provided by Vite.

### Backend Verification

```powershell
cd backend
.\mvnw.cmd verify
```

### Frontend Production Build

```bash
cd frontend
npm run build
```

---

## 14. Environment Configuration

Configure infrastructure credentials using environment variables.

| Variable | Purpose |
|---|---|
| `SPRING_DATASOURCE_URL` | PostgreSQL connection URL |
| `SPRING_DATASOURCE_USERNAME` | Database username |
| `SPRING_DATASOURCE_PASSWORD` | Database password |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | Kafka bootstrap servers |
| `SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL` | Kafka security protocol |
| `SPRING_KAFKA_PROPERTIES_SASL_MECHANISM` | Kafka SASL mechanism |
| `SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG` | Kafka authentication configuration |
| `SPRING_DATA_REDIS_HOST` | Valkey hostname |
| `SPRING_DATA_REDIS_PORT` | Valkey port |
| `SPRING_DATA_REDIS_USERNAME` | Valkey username |
| `SPRING_DATA_REDIS_PASSWORD` | Valkey password |
| `SPRING_DATA_REDIS_SSL_ENABLED` | SSL connectivity |
| `JWT_SECRET` | JWT signing secret |

Never commit production credentials, passwords, or private keys to the repository.

---

## 15. Testing and Verification

The backend has been verified using the Maven verification lifecycle.

| Verification | Result |
|---|---|
| Backend Maven Verification | PASSED |
| Automated Tests | 12 |
| Failures | 0 |
| Errors | 0 |
| Skipped | 0 |
| Frontend Production Build | PASSED |

Functional scenarios include:
- Workflow creation.
- Task dependency validation.
- Circular dependency detection.
- Simulated task execution.
- HTTP request execution.
- Retry behavior.
- Failure propagation.
- Dependency-based task skipping.
- Execution history.

---

## 16. Deployment Architecture

FlowPilot uses Render and Aiven for cloud deployment.

| Component | Provider |
|---|---|
| Frontend | Render |
| Backend | Render |
| PostgreSQL | Render |
| Apache Kafka | Aiven |
| Valkey | Aiven |

The frontend communicates with the deployed backend through its configured API base URL.

The backend connects to managed infrastructure using environment-based configuration.

---

## 17. Future Enhancements

Potential areas of improvement include:

- Advanced workflow visualization.
- Expanded execution analytics.
- Additional external task integrations.
- Enhanced monitoring and observability.
- Improved workflow scheduling.
- Advanced execution recovery mechanisms.
- More comprehensive integration testing.
- Distributed tracing.

---

## 18. Engineering Concepts Demonstrated

FlowPilot brings together practical software engineering and distributed systems concepts:

- Distributed system architecture.
- Event-driven architecture.
- Asynchronous processing.
- Message-driven communication.
- DAG-based scheduling.
- Concurrent task execution.
- Transactional Outbox Pattern.
- Retry and failure management.
- Distributed locking.
- REST API development.
- JWT authentication.
- Workspace-level data isolation.
- Database migration management.
- Containerization.
- Cloud deployment.

---

## 19. Author

**Brinda Shree**

Computer Science and Engineering

GitHub: [brinda410](https://github.com/brinda410)

---

## License

Copyright (c) 2026 Brinda Shree.

All rights reserved.

FlowPilot is an original software project developed and maintained by Brinda Shree.

No permission is granted to copy, redistribute, modify, or commercially use this project without prior written permission from the author.
