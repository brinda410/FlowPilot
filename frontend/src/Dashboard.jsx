import { useCallback, useEffect, useMemo, useState } from "react";

import {
  LayoutDashboard, Workflow, Activity, History, Settings, Plus,
  Search, RefreshCw, Play, Clock3, CheckCircle2, XCircle,
  AlertCircle, LoaderCircle, ChevronRight, Menu, X, ArrowUpRight,
  Zap, Server, ListTodo, Eye, Trash2, ShieldCheck, CircleHelp,
  LogOut, GitBranch, Globe, Code2
} from "lucide-react";

const navigation = [
  { id: "overview", label: "Overview", icon: LayoutDashboard },
  { id: "workflows", label: "Workflows", icon: Workflow },
  { id: "executions", label: "Executions", icon: Activity },
  { id: "tasks", label: "Task Monitor", icon: ListTodo },
  { id: "history", label: "Execution History", icon: History },
  { id: "settings", label: "Settings", icon: Settings },
];

const getId = (item) =>
  item?.id || item?.workflowId || item?.executionId || item?._id || "";

const getWorkflowName = (workflow) =>
  workflow?.name || workflow?.workflowName || "Untitled workflow";

const getStatus = (item) =>
  String(item?.status || "UNKNOWN").toUpperCase();

const getList = (data, key) => {
  if (Array.isArray(data)) return data;
  if (Array.isArray(data?.content)) return data.content;
  if (Array.isArray(data?.[key])) return data[key];
  if (Array.isArray(data?.data)) return data.data;
  return [];
};

const formatDate = (value) => {
  if (!value) return "Not available";

  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Not available";

  return date.toLocaleString([], {
    dateStyle: "medium",
    timeStyle: "short",
  });
};

const getExecutionDate = (item) =>
  item?.startedAt || item?.createdAt || item?.startTime || 0;

/* =========================================================
   TASK DEPENDENCY RESOLVER
   ========================================================= */

function getTaskDependencies(task, allTasks = []) {
  const dependencies = Array.isArray(task?.dependencies)
    ? task.dependencies
    : Array.isArray(task?.dependsOn)
      ? task.dependsOn
      : [];

  if (!dependencies.length) return "None";

  return dependencies
    .map((dependency) => {
      const dependencyKey =
        typeof dependency === "string"
          ? dependency
          : dependency?.taskKey ||
            dependency?.key ||
            dependency?.id;

      if (!dependencyKey) return null;

      const matchedTask = allTasks.find((item) => {
        const taskIdentifiers = [
          item?.taskKey,
          item?.key,
          item?.id,
          item?._id,
        ]
          .filter((value) => value !== undefined && value !== null)
          .map(String);

        return taskIdentifiers.includes(String(dependencyKey));
      });

      return (
        matchedTask?.name ||
        matchedTask?.taskName ||
        matchedTask?.key ||
        String(dependencyKey)
      );
    })
    .filter(Boolean)
    .join(", ") || "None";
}

/* =========================================================
   STATUS BADGE
   ========================================================= */

function StatusBadge({ status }) {
  const normalized = getStatus({ status });
  let className = "status-neutral";
  let icon = <Clock3 size={13} />;

  if (["COMPLETED", "SUCCESS", "SUCCEEDED"].includes(normalized)) {
    className = "status-success";
    icon = <CheckCircle2 size={13} />;
  } else if (["FAILED", "ERROR", "CANCELLED"].includes(normalized)) {
    className = "status-failed";
    icon = <XCircle size={13} />;
  } else if (
    ["RUNNING", "IN_PROGRESS", "PROCESSING"].includes(normalized)
  ) {
    className = "status-running";
    icon = <LoaderCircle size={13} />;
  } else if (normalized === "PENDING") {
    className = "status-pending";
  }

  return (
    <span className={`status-badge ${className}`}>
      {icon}
      {normalized.replaceAll("_", " ")}
    </span>
  );
}

/* =========================================================
   EMPTY STATE
   ========================================================= */

function EmptyState({ icon: Icon = Workflow, title, description, action }) {
  return (
    <div className="empty-state">
      <div className="empty-icon"><Icon size={25} /></div>
      <h3>{title}</h3>
      <p>{description}</p>
      {action}
    </div>
  );
}

/* =========================================================
   STAT CARD
   ========================================================= */

function StatCard({ icon: Icon, label, value, description, onClick }) {
  const clickable = Boolean(onClick);

  return (
    <div
      className={`stat-card ${clickable ? "stat-card-clickable" : ""}`}
      onClick={onClick}
      onKeyDown={(event) => {
        if (clickable && ["Enter", " "].includes(event.key)) {
          event.preventDefault();
          onClick();
        }
      }}
      role={clickable ? "button" : undefined}
      tabIndex={clickable ? 0 : undefined}
    >
      <div className="stat-top">
        <div className="stat-icon"><Icon size={20} /></div>
        {clickable && <ArrowUpRight size={16} className="stat-arrow" />}
      </div>
      <span className="stat-label">{label}</span>
      <strong className="stat-value">{value}</strong>
      <span className="stat-description">{description}</span>
    </div>
  );
}

/* =========================================================
   TASK TYPE BADGE
   ========================================================= */

function TaskTypeBadge({ type }) {
  const normalized = String(type || "SIMULATED").toUpperCase();

  return (
    <span
      style={{
        display: "inline-flex",
        alignItems: "center",
        gap: 6,
        padding: "5px 9px",
        borderRadius: 6,
        background: normalized === "HTTP_REQUEST" ? "#EFF4FF" : "#F2F4F7",
        color: normalized === "HTTP_REQUEST" ? "#2F6BFF" : "#475467",
        border: `1px solid ${
          normalized === "HTTP_REQUEST" ? "#D6E4FF" : "#EAECF0"
        }`,
        fontSize: 11,
        fontWeight: 700,
        whiteSpace: "nowrap",
      }}
    >
      {normalized === "HTTP_REQUEST" ? (
        <Globe size={12} />
      ) : (
        <Code2 size={12} />
      )}
      {normalized.replaceAll("_", " ")}
    </span>
  );
}

/* =========================================================
   WORKFLOW BUILDER
   ========================================================= */

function WorkflowModal({ onClose, onCreate, creating }) {
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [formError, setFormError] = useState("");

  const [tasks, setTasks] = useState([
    {
      key: "task-1",
      name: "",
      description: "",
      dependsOn: [],
      maxRetries: 3,
      type: "SIMULATED",
      httpConfig: {
        url: "",
        method: "GET",
        timeoutMs: 5000,
        headers: "{}",
        body: "",
      },
    },
  ]);

  const fieldStyle = {
    width: "100%",
    boxSizing: "border-box",
    fontFamily: "inherit",
    fontSize: 13,
    color: "#101828",
  };

  const labelStyle = {
    display: "flex",
    alignItems: "center",
    gap: 7,
    fontFamily: "inherit",
    fontSize: 11,
    fontWeight: 700,
    letterSpacing: "0.06em",
    color: "#475467",
  };

  const addTask = () => {
    setTasks((previous) => [
      ...previous,
      {
        key: `task-${Date.now()}-${previous.length}`,
        name: "",
        description: "",
        dependsOn: [],
        maxRetries: 3,
        type: "SIMULATED",
        httpConfig: {
          url: "",
          method: "GET",
          timeoutMs: 5000,
          headers: "{}",
          body: "",
        },
      },
    ]);
    setFormError("");
  };

  const updateTask = (key, field, value) => {
    setTasks((previous) =>
      previous.map((task) =>
        task.key === key ? { ...task, [field]: value } : task
      )
    );
    setFormError("");
  };

  const updateHttpConfig = (key, field, value) => {
    setTasks((previous) =>
      previous.map((task) =>
        task.key === key
          ? {
              ...task,
              httpConfig: {
                ...task.httpConfig,
                [field]: value,
              },
            }
          : task
      )
    );
    setFormError("");
  };

  const updateDependencies = (taskKey, selectedKeys) => {
    setTasks((previous) =>
      previous.map((task) =>
        task.key === taskKey
          ? { ...task, dependsOn: selectedKeys }
          : task
      )
    );
    setFormError("");
  };

  const removeTask = (key) => {
    if (tasks.length <= 1) return;

    setTasks((previous) =>
      previous
        .filter((task) => task.key !== key)
        .map((task) => ({
          ...task,
          dependsOn: task.dependsOn.filter(
            (dependencyKey) => dependencyKey !== key
          ),
        }))
    );

    setFormError("");
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    setFormError("");

    if (!name.trim()) {
      setFormError("Please enter a workflow name.");
      return;
    }

    const namedTasks = tasks.filter((task) => task.name.trim());

    if (!namedTasks.length) {
      setFormError("Add at least one task with a name.");
      return;
    }

    const namedTaskKeys = new Set(namedTasks.map((task) => task.key));

    for (const task of namedTasks) {
      const invalidDependency = task.dependsOn.find(
        (dependencyKey) => !namedTaskKeys.has(dependencyKey)
      );

      if (invalidDependency) {
        setFormError(
          `Task "${task.name}" depends on an unnamed task. Please name it or remove the dependency.`
        );
        return;
      }
    }

    const cleanTasks = [];

    try {
      for (const task of namedTasks) {
        const cleanTask = {
          key: task.key,
          name: task.name.trim(),
          description: task.description.trim(),
          dependsOn: task.dependsOn.filter((dependencyKey) =>
            namedTaskKeys.has(dependencyKey)
          ),
          maxRetries: Math.min(
            10,
            Math.max(0, Number(task.maxRetries) || 0)
          ),
          type: task.type || "SIMULATED",
        };

        if (cleanTask.type === "HTTP_REQUEST") {
          const url = task.httpConfig.url.trim();

          if (!url) {
            throw new Error(
              `Enter a URL for HTTP Request task "${task.name}".`
            );
          }

          let parsedUrl;

          try {
            parsedUrl = new URL(url);
          } catch {
            throw new Error(
              `Enter a valid URL for HTTP Request task "${task.name}".`
            );
          }

          if (!["http:", "https:"].includes(parsedUrl.protocol)) {
            throw new Error("HTTP Request URLs must use HTTP or HTTPS.");
          }

          let headers;

          try {
            headers = JSON.parse(task.httpConfig.headers || "{}");
          } catch {
            throw new Error(
              `Headers for "${task.name}" must be valid JSON.`
            );
          }

          if (
            !headers ||
            typeof headers !== "object" ||
            Array.isArray(headers)
          ) {
            throw new Error(
              `Headers for "${task.name}" must be a JSON object.`
            );
          }

          cleanTask.config = {
            url,
            method: task.httpConfig.method,
            timeoutMs: Math.min(
              10000,
              Math.max(100, Number(task.httpConfig.timeoutMs) || 5000)
            ),
            headers,
            body: task.httpConfig.body || "",
          };
        }

        cleanTasks.push(cleanTask);
      }
    } catch (validationError) {
      setFormError(validationError.message);
      return;
    }

    onCreate({
      name: name.trim(),
      description: description.trim(),
      tasks: cleanTasks,
    });
  };

  return (
    <div
      className="modal-overlay"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !creating) onClose();
      }}
    >
      <div
        className="modal-card"
        role="dialog"
        aria-modal="true"
        aria-labelledby="workflow-modal-title"
        style={{
          maxWidth: 780,
          fontFamily: "inherit",
        }}
      >
        <div className="modal-header">
          <div>
            <span className="eyebrow">WORKFLOW BUILDER</span>
            <h2 id="workflow-modal-title">Create a workflow</h2>
            <p>Design your automation, one task at a time.</p>
          </div>

          <button
            type="button"
            className="icon-button"
            onClick={onClose}
            disabled={creating}
            aria-label="Close"
          >
            <X size={20} />
          </button>
        </div>

        <form onSubmit={handleSubmit}>
          <div className="form-field">
            <label style={labelStyle}>WORKFLOW NAME</label>
            <input
              className="standard-input"
              style={fieldStyle}
              value={name}
              onChange={(event) => setName(event.target.value)}
              placeholder="e.g. Customer onboarding"
              maxLength={120}
              required
              autoFocus
            />
          </div>

          <div className="form-field">
            <label style={labelStyle}>DESCRIPTION</label>
            <textarea
              className="standard-input"
              style={fieldStyle}
              rows={3}
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              placeholder="Describe what this workflow does..."
              maxLength={1000}
            />
          </div>

          <div className="task-builder-heading">
            <div>
              <h3>Workflow tasks</h3>
              <p>Connect tasks to define how your automation runs.</p>
            </div>

            <button
              type="button"
              className="secondary-button small-button"
              onClick={addTask}
            >
              <Plus size={15} />
              Add task
            </button>
          </div>

          <div className="builder-task-list">
            {tasks.map((task, index) => {
              const availableDependencies = tasks.filter(
                (candidate) => candidate.key !== task.key
              );

              return (
                <div
                  className="builder-task"
                  key={task.key}
                  style={{
                    padding: 20,
                    marginBottom: 16,
                    border: "1px solid #EAECF0",
                    borderRadius: 12,
                    background: "#FFFFFF",
                    boxShadow: "0 2px 8px rgba(16,24,40,0.035)",
                    fontFamily: "inherit",
                  }}
                >
                  <div className="builder-task-top">
                    <span className="task-number">
                      {String(index + 1).padStart(2, "0")}
                    </span>

                    <strong>Task {index + 1}</strong>

                    {tasks.length > 1 && (
                      <button
                        type="button"
                        className="remove-task-button"
                        onClick={() => removeTask(task.key)}
                        aria-label={`Remove task ${index + 1}`}
                      >
                        <Trash2 size={15} />
                      </button>
                    )}
                  </div>

                  <input
                    className="standard-input"
                    style={fieldStyle}
                    placeholder="Task name"
                    value={task.name}
                    maxLength={120}
                    onChange={(event) =>
                      updateTask(task.key, "name", event.target.value)
                    }
                  />

                  <input
                    className="standard-input"
                    style={fieldStyle}
                    placeholder="Task description (optional)"
                    value={task.description}
                    maxLength={500}
                    onChange={(event) =>
                      updateTask(
                        task.key,
                        "description",
                        event.target.value
                      )
                    }
                  />

                  <div className="form-field compact-field">
                    <label style={labelStyle}>TASK TYPE</label>
                    <select
                      className="standard-input"
                      style={fieldStyle}
                      value={task.type}
                      onChange={(event) =>
                        updateTask(task.key, "type", event.target.value)
                      }
                    >
                      <option value="SIMULATED">Simulated Task</option>
                      <option value="HTTP_REQUEST">HTTP Request</option>
                    </select>
                  </div>

                  {task.type === "HTTP_REQUEST" && (
                    <div
                      style={{
                        marginTop: 16,
                        padding: 18,
                        border: "1px solid #D0D5DD",
                        borderRadius: 12,
                        background: "#F8FAFC",
                      }}
                    >
                      <div
                        style={{
                          display: "flex",
                          alignItems: "center",
                          gap: 9,
                          marginBottom: 18,
                          color: "#2F6BFF",
                          fontSize: 12,
                          fontWeight: 700,
                          letterSpacing: "0.06em",
                        }}
                      >
                        <Globe size={17} />
                        HTTP REQUEST CONFIGURATION
                      </div>

                      <div className="form-field">
                        <label style={labelStyle}>REQUEST URL</label>
                        <input
                          className="standard-input"
                          style={fieldStyle}
                          type="url"
                          placeholder="https://jsonplaceholder.typicode.com/todos/1"
                          value={task.httpConfig.url}
                          onChange={(event) =>
                            updateHttpConfig(
                              task.key,
                              "url",
                              event.target.value
                            )
                          }
                        />
                      </div>

                      <div
                        style={{
                          display: "grid",
                          gridTemplateColumns:
                            "repeat(auto-fit, minmax(140px, 1fr))",
                          gap: 12,
                        }}
                      >
                        <div className="form-field">
                          <label style={labelStyle}>HTTP METHOD</label>
                          <select
                            className="standard-input"
                            style={fieldStyle}
                            value={task.httpConfig.method}
                            onChange={(event) =>
                              updateHttpConfig(
                                task.key,
                                "method",
                                event.target.value
                              )
                            }
                          >
                            {["GET", "POST", "PUT", "PATCH", "DELETE"].map(
                              (method) => (
                                <option key={method} value={method}>
                                  {method}
                                </option>
                              )
                            )}
                          </select>
                        </div>

                        <div className="form-field">
                          <label style={labelStyle}>TIMEOUT (MS)</label>
                          <input
                            className="standard-input"
                            style={fieldStyle}
                            type="number"
                            min="100"
                            max="10000"
                            value={task.httpConfig.timeoutMs}
                            onChange={(event) =>
                              updateHttpConfig(
                                task.key,
                                "timeoutMs",
                                event.target.value
                              )
                            }
                          />
                        </div>
                      </div>

                      <div className="form-field">
                        <label style={labelStyle}>HEADERS (JSON)</label>
                        <textarea
                          className="standard-input"
                          style={{
                            ...fieldStyle,
                            fontFamily: "monospace",
                            lineHeight: 1.6,
                          }}
                          rows={4}
                          spellCheck="false"
                          value={task.httpConfig.headers}
                          onChange={(event) =>
                            updateHttpConfig(
                              task.key,
                              "headers",
                              event.target.value
                            )
                          }
                          placeholder={'{\n  "Accept": "application/json"\n}'}
                        />
                        <small
                          style={{
                            display: "block",
                            color: "#667085",
                            fontSize: 12,
                            lineHeight: 1.6,
                          }}
                        >
                          Optional request headers. Avoid sharing sensitive
                          credentials in screenshots or workflow exports.
                        </small>
                      </div>

                      {["POST", "PUT", "PATCH"].includes(
                        task.httpConfig.method
                      ) && (
                        <div className="form-field">
                          <label style={labelStyle}>REQUEST BODY</label>
                          <textarea
                            className="standard-input"
                            style={{
                              ...fieldStyle,
                              fontFamily: "monospace",
                              lineHeight: 1.6,
                            }}
                            rows={5}
                            spellCheck="false"
                            value={task.httpConfig.body}
                            onChange={(event) =>
                              updateHttpConfig(
                                task.key,
                                "body",
                                event.target.value
                              )
                            }
                            placeholder={'{\n  "title": "FlowPilot request",\n  "completed": false\n}'}
                          />
                        </div>
                      )}
                    </div>
                  )}

                  <div className="form-field compact-field">
                    <label style={labelStyle}>MAX RETRIES</label>
                    <input
                      className="standard-input"
                      style={fieldStyle}
                      type="number"
                      min="0"
                      max="10"
                      value={task.maxRetries}
                      onChange={(event) =>
                        updateTask(
                          task.key,
                          "maxRetries",
                          event.target.value
                        )
                      }
                    />
                  </div>

                  <div
                    className="form-field dependency-field"
                    style={{
                      display: "flex",
                      flexDirection: "column",
                      alignItems: "stretch",
                      gap: 10,
                      marginTop: 18,
                    }}
                  >
                    <label style={labelStyle}>
                      <GitBranch size={14} />
                      DEPENDS ON
                    </label>

                    {availableDependencies.length === 0 ? (
                      <div
                        style={{
                          padding: "13px 15px",
                          border: "1px solid #EAECF0",
                          borderRadius: 9,
                          background: "#F8FAFC",
                          color: "#667085",
                          fontSize: 13,
                        }}
                      >
                        No prerequisites available for this task.
                      </div>
                    ) : (
                      <>
                        <select
                          className="standard-input dependency-select"
                          style={{
                            ...fieldStyle,
                            minHeight: 90,
                            padding: 10,
                            borderRadius: 9,
                            background: "#FFFFFF",
                            lineHeight: 1.8,
                            outlineColor: "#2F6BFF",
                          }}
                          multiple
                          value={task.dependsOn}
                          onChange={(event) => {
                            const selectedKeys = Array.from(
                              event.target.selectedOptions,
                              (option) => option.value
                            );
                            updateDependencies(task.key, selectedKeys);
                          }}
                          aria-label={`Dependencies for task ${index + 1}`}
                        >
                          {availableDependencies.map((dependency) => {
                            const dependencyIndex = tasks.findIndex(
                              (item) => item.key === dependency.key
                            );

                            return (
                              <option
                                key={dependency.key}
                                value={dependency.key}
                              >
                                {`Task ${dependencyIndex + 1}: ${
                                  dependency.name.trim() || "Unnamed task"
                                }`}
                              </option>
                            );
                          })}
                        </select>

                        <small
                          style={{
                            display: "block",
                            color: "#667085",
                            fontSize: 12,
                            lineHeight: 1.6,
                          }}
                        >
                          Hold Ctrl (Windows) or Command (Mac) to select
                          multiple prerequisites. This task waits until all
                          selected tasks complete.
                        </small>
                      </>
                    )}
                  </div>
                </div>
              );
            })}
          </div>

          {formError && (
            <div className="notification notification-error" role="alert">
              <AlertCircle size={16} />
              <span>{formError}</span>
            </div>
          )}

          <div className="modal-actions">
            <button
              type="button"
              className="secondary-button"
              onClick={onClose}
              disabled={creating}
            >
              Cancel
            </button>

            <button
              type="submit"
              className="primary-button"
              disabled={creating || !name.trim()}
            >
              {creating ? (
                <>
                  <LoaderCircle size={16} className="spin-icon" />
                  Creating...
                </>
              ) : (
                <>
                  Create workflow
                  <ArrowUpRight size={16} />
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

/* =========================================================
   EXECUTION DETAILS
   ========================================================= */

function ExecutionDetails({ execution, onClose }) {
  if (!execution) return null;

  const tasks = Array.isArray(execution.tasks) ? execution.tasks : [];

  const parseOutput = (output) => {
    if (output === null || output === undefined || output === "") {
      return { kind: "empty", value: "No output recorded for this task." };
    }

    let parsed = output;

    if (typeof output === "string") {
      try {
        parsed = JSON.parse(output);
      } catch {
        return { kind: "text", value: output };
      }
    }

    if (
      parsed &&
      typeof parsed === "object" &&
      !Array.isArray(parsed) &&
      ("status" in parsed || "successful" in parsed || "body" in parsed)
    ) {
      let body = parsed.body;

      if (typeof body === "string") {
        try {
          body = JSON.parse(body);
        } catch {
          // Keep a plain-text response body as-is.
        }
      }

      return {
        kind: "http",
        status: parsed.status,
        successful: parsed.successful,
        body,
      };
    }

    return {
      kind: "json",
      value: parsed,
    };
  };

  const formatOutput = (value) => {
    if (typeof value === "string") return value;

    try {
      return JSON.stringify(value, null, 2);
    } catch {
      return String(value);
    }
  };

  const cardStyle = {
    marginTop: 14,
    padding: 17,
    border: "1px solid #D0D5DD",
    borderRadius: 11,
    background: "#FFFFFF",
  };

  const codeStyle = {
    margin: "10px 0 0",
    padding: 14,
    borderRadius: 8,
    background: "#F2F4F7",
    border: "1px solid #EAECF0",
    color: "#101828",
    fontSize: 12,
    lineHeight: 1.7,
    fontFamily: "Consolas, Monaco, monospace",
    whiteSpace: "pre-wrap",
    overflowWrap: "anywhere",
    overflowX: "auto",
    maxHeight: 320,
    overflowY: "auto",
  };

  const detailLabelStyle = {
    display: "block",
    color: "#667085",
    fontSize: 10,
    fontWeight: 700,
    letterSpacing: "0.07em",
    textTransform: "uppercase",
    marginBottom: 6,
  };

  return (
    <div
      className="modal-overlay"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <div
        className="modal-card details-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="execution-modal-title"
        style={{
          maxWidth: 850,
          maxHeight: "90vh",
          overflowY: "auto",
        }}
      >
        <div className="modal-header">
          <div>
            <span className="eyebrow">EXECUTION DETAILS</span>
            <h2 id="execution-modal-title">Execution overview</h2>
          </div>

          <button
            type="button"
            className="icon-button"
            onClick={onClose}
            aria-label="Close"
          >
            <X size={20} />
          </button>
        </div>

        <div className="details-content">
          <div className="detail-row">
            <span>Execution ID</span>
            <strong>{getId(execution) || "Unavailable"}</strong>
          </div>

          <div className="detail-row">
            <span>Status</span>
            <StatusBadge status={execution.status} />
          </div>

          <div className="detail-row">
            <span>Workflow</span>
            <strong>
              {execution.workflowName || execution.name || "Workflow execution"}
            </strong>
          </div>

          <div className="detail-row">
            <span>Started</span>
            <strong>{formatDate(getExecutionDate(execution))}</strong>
          </div>

          <div className="detail-row">
            <span>Completed</span>
            <strong>
              {formatDate(execution.completedAt || execution.endTime)}
            </strong>
          </div>

          {(execution.errorMessage || execution.error) && (
            <div
              style={{
                ...cardStyle,
                background: "#FEF3F2",
                borderColor: "#FDA29B",
              }}
            >
              <div
                style={{
                  display: "flex",
                  alignItems: "center",
                  gap: 8,
                  color: "#B42318",
                  fontSize: 13,
                  fontWeight: 700,
                }}
              >
                <AlertCircle size={17} />
                Execution error
              </div>

              <p
                style={{
                  margin: "9px 0 0",
                  color: "#912018",
                  fontSize: 13,
                  lineHeight: 1.6,
                  overflowWrap: "anywhere",
                }}
              >
                {execution.errorMessage || execution.error}
              </p>
            </div>
          )}

          {/* TASK OUTPUTS */}

          <div style={{ marginTop: 28 }}>
            <div
              style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                gap: 12,
                flexWrap: "wrap",
                marginBottom: 15,
              }}
            >
              <div>
                <h3
                  style={{
                    margin: 0,
                    color: "#101828",
                    fontSize: 16,
                    fontWeight: 700,
                  }}
                >
                  Task execution results
                </h3>

                <p
                  style={{
                    margin: "5px 0 0",
                    color: "#667085",
                    fontSize: 12,
                  }}
                >
                  {tasks.length} task{tasks.length === 1 ? "" : "s"} recorded
                </p>
              </div>
            </div>

            {tasks.length === 0 ? (
              <div
                style={{
                  padding: 24,
                  border: "1px dashed #D0D5DD",
                  borderRadius: 10,
                  textAlign: "center",
                  color: "#667085",
                  fontSize: 13,
                }}
              >
                No task-level execution data available.
              </div>
            ) : (
              <div
                style={{
                  display: "flex",
                  flexDirection: "column",
                  gap: 14,
                }}
              >
                {tasks.map((task, index) => {
                  const output = parseOutput(task.output);
                  const taskStatus = getStatus(task);

                  const taskName =
                    task.taskName ||
                    task.name ||
                    task.taskKey ||
                    task.key ||
                    `Task ${index + 1}`;

                  const retryCount =
                    task.retryCount ?? task.retries ?? 0;

                  const hasHttpStatus =
                    output.kind === "http" &&
                    output.status !== null &&
                    output.status !== undefined;

                  const isHttpSuccessful =
                    output.kind === "http" &&
                    output.successful === true;

                  return (
                    <div
                      key={task.id || task.taskKey || task.key || index}
                      style={cardStyle}
                    >
                      {/* TASK TITLE AND STATUS */}

                      <div
                        style={{
                          display: "flex",
                          justifyContent: "space-between",
                          alignItems: "flex-start",
                          gap: 12,
                          flexWrap: "wrap",
                        }}
                      >
                        <div>
                          <span style={detailLabelStyle}>
                            TASK {index + 1}
                          </span>

                          <h4
                            style={{
                              margin: 0,
                              color: "#101828",
                              fontSize: 14,
                              fontWeight: 700,
                            }}
                          >
                            {taskName}
                          </h4>

                          {task.type && (
                            <div style={{ marginTop: 9 }}>
                              <TaskTypeBadge type={task.type} />
                            </div>
                          )}
                        </div>

                        <StatusBadge status={task.status} />
                      </div>

                      {/* TASK METADATA */}

                      <div
                        style={{
                          display: "grid",
                          gridTemplateColumns:
                            "repeat(auto-fit, minmax(135px, 1fr))",
                          gap: 14,
                          marginTop: 18,
                          padding: "13px 0",
                          borderTop: "1px solid #EAECF0",
                          borderBottom: "1px solid #EAECF0",
                        }}
                      >
                        <div>
                          <span style={detailLabelStyle}>Retries</span>
                          <strong
                            style={{
                              color: "#101828",
                              fontSize: 13,
                            }}
                          >
                            {retryCount}
                          </strong>
                        </div>

                        <div>
                          <span style={detailLabelStyle}>Started</span>
                          <strong
                            style={{
                              color: "#101828",
                              fontSize: 12,
                            }}
                          >
                            {formatDate(task.startedAt)}
                          </strong>
                        </div>

                        <div>
                          <span style={detailLabelStyle}>Completed</span>
                          <strong
                            style={{
                              color: "#101828",
                              fontSize: 12,
                            }}
                          >
                            {formatDate(task.completedAt)}
                          </strong>
                        </div>
                      </div>

                      {/* HTTP RESPONSE STATUS */}

                      {hasHttpStatus && (
                        <div
                          style={{
                            display: "flex",
                            alignItems: "center",
                            justifyContent: "space-between",
                            gap: 12,
                            flexWrap: "wrap",
                            marginTop: 16,
                            padding: "12px 14px",
                            borderRadius: 9,
                            background: isHttpSuccessful
                              ? "#ECFDF3"
                              : "#FEF3F2",
                            border: `1px solid ${
                              isHttpSuccessful ? "#ABEFC6" : "#FDA29B"
                            }`,
                          }}
                        >
                          <div
                            style={{
                              display: "flex",
                              alignItems: "center",
                              gap: 9,
                              color: isHttpSuccessful
                                ? "#027A48"
                                : "#B42318",
                              fontSize: 13,
                              fontWeight: 700,
                            }}
                          >
                            {isHttpSuccessful ? (
                              <CheckCircle2 size={17} />
                            ) : (
                              <XCircle size={17} />
                            )}
                            HTTP response
                          </div>

                          <strong
                            style={{
                              color: isHttpSuccessful
                                ? "#027A48"
                                : "#B42318",
                              fontSize: 13,
                            }}
                          >
                            {output.status}
                            {isHttpSuccessful ? " · Successful" : " · Failed"}
                          </strong>
                        </div>
                      )}

                      {/* TASK ERROR */}

                      {(task.errorMessage || task.error) && (
                        <div
                          style={{
                            marginTop: 15,
                            padding: 13,
                            borderRadius: 9,
                            background: "#FEF3F2",
                            border: "1px solid #FDA29B",
                          }}
                        >
                          <div
                            style={{
                              display: "flex",
                              alignItems: "center",
                              gap: 7,
                              color: "#B42318",
                              fontSize: 12,
                              fontWeight: 700,
                            }}
                          >
                            <AlertCircle size={15} />
                            Task error
                          </div>

                          <p
                            style={{
                              margin: "7px 0 0",
                              color: "#912018",
                              fontSize: 12,
                              lineHeight: 1.6,
                              overflowWrap: "anywhere",
                            }}
                          >
                            {task.errorMessage || task.error}
                          </p>
                        </div>
                      )}

                      {/* TASK OUTPUT */}

                      <div style={{ marginTop: 17 }}>
                        <div
                          style={{
                            display: "flex",
                            alignItems: "center",
                            justifyContent: "space-between",
                            gap: 10,
                          }}
                        >
                          <span
                            style={{
                              color: "#475467",
                              fontSize: 11,
                              fontWeight: 700,
                              letterSpacing: "0.06em",
                            }}
                          >
                            TASK OUTPUT
                          </span>

                          {output.kind === "http" && (
                            <span
                              style={{
                                display: "inline-flex",
                                alignItems: "center",
                                gap: 5,
                                color: "#2F6BFF",
                                fontSize: 11,
                                fontWeight: 700,
                              }}
                            >
                              <Globe size={13} />
                              HTTP RESPONSE
                            </span>
                          )}
                        </div>

                        {output.kind === "empty" ? (
                          <div
                            style={{
                              ...codeStyle,
                              color: "#667085",
                              fontFamily: "inherit",
                            }}
                          >
                            {output.value}
                          </div>
                        ) : output.kind === "http" ? (
                          <div>
                            <span
                              style={{
                                display: "block",
                                marginTop: 14,
                                color: "#475467",
                                fontSize: 11,
                                fontWeight: 700,
                              }}
                            >
                              RESPONSE BODY
                            </span>

                            <pre style={codeStyle}>
                              {formatOutput(output.body)}
                            </pre>
                          </div>
                        ) : (
                          <pre style={codeStyle}>
                            {formatOutput(output.value)}
                          </pre>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* RAW EXECUTION DATA */}

          <details
            style={{
              marginTop: 24,
              border: "1px solid #D0D5DD",
              borderRadius: 10,
              background: "#FFFFFF",
              overflow: "hidden",
            }}
          >
            <summary
              style={{
                padding: "14px 16px",
                color: "#475467",
                fontSize: 12,
                fontWeight: 700,
                cursor: "pointer",
                userSelect: "none",
              }}
            >
              Available execution data (JSON)
            </summary>

            <div style={{ padding: "0 14px 14px" }}>
              <pre style={codeStyle}>
                {JSON.stringify(execution, null, 2)}
              </pre>
            </div>
          </details>
        </div>
      </div>
    </div>
  );
}

/* =========================================================
   EXECUTION TABLE
   ========================================================= */

function ExecutionTable({ executions, onSelect }) {
  if (!executions.length) {
    return (
      <EmptyState
        icon={Activity}
        title="No executions yet"
        description="Execute a workflow to see its execution records here."
      />
    );
  }

  return (
    <div className="data-table-wrap">
      <table className="data-table">
        <thead>
          <tr>
            <th>Execution</th>
            <th>Workflow</th>
            <th>Status</th>
            <th>Started</th>
            <th>Details</th>
          </tr>
        </thead>

        <tbody>
          {executions.map((execution, index) => (
            <tr key={getId(execution) || index}>
              <td>
                <strong>
                  {String(getId(execution) || `Execution ${index + 1}`).slice(
                    0,
                    14
                  )}
                </strong>
              </td>

              <td>
                {execution.workflowName || execution.name || "Workflow"}
              </td>

              <td><StatusBadge status={execution.status} /></td>

              <td>{formatDate(getExecutionDate(execution))}</td>

              <td>
                <button
                  type="button"
                  className="table-action"
                  onClick={() => onSelect(execution)}
                >
                  <Eye size={16} />
                  View
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/* =========================================================
   MAIN DASHBOARD
   ========================================================= */

export default function Dashboard({ user, apiRequest, onLogout }) {
  const [activePage, setActivePage] = useState("overview");
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const [workflows, setWorkflows] = useState([]);
  const [executions, setExecutions] = useState([]);
  const [health, setHealth] = useState(null);

  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [creating, setCreating] = useState(false);
  const [executingId, setExecutingId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  const [search, setSearch] = useState("");
  const [executionFilter, setExecutionFilter] = useState("ALL");

  const [showCreateModal, setShowCreateModal] = useState(false);
  const [selectedExecution, setSelectedExecution] = useState(null);

  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const token = user.accessToken;

  const historyStorageKey = `flowpilot.workflowIds.${
    user.workspaceId || user.workspaceName || user.email || "default"
  }`;

  const loadDashboard = useCallback(
    async (showRefresh = false) => {
      if (showRefresh) setRefreshing(true);
      else setLoading(true);

      setError("");

      try {
        const results = await Promise.allSettled([
          apiRequest("/api/workflows", { token }),
          apiRequest("/actuator/health", { token }),
        ]);

        const workflowResult = results[0];
        const healthResult = results[1];

        if (workflowResult.status !== "fulfilled") {
          throw workflowResult.reason;
        }

        const workflowList = getList(workflowResult.value, "workflows");
        setWorkflows(workflowList);

        const currentIds = workflowList
          .map((workflow) => String(getId(workflow)))
          .filter(Boolean);

        let rememberedIds = [];

        try {
          rememberedIds = JSON.parse(
            localStorage.getItem(historyStorageKey) || "[]"
          );
          if (!Array.isArray(rememberedIds)) rememberedIds = [];
        } catch {
          rememberedIds = [];
        }

        const allKnownIds = [
          ...new Set([...rememberedIds, ...currentIds]),
        ];

        localStorage.setItem(
          historyStorageKey,
          JSON.stringify(allKnownIds)
        );

        const executionResults = await Promise.allSettled(
          allKnownIds.map((id) =>
            apiRequest(
              `/api/workflows/${encodeURIComponent(id)}/executions`,
              { token }
            )
          )
        );

        const combined = [];

        executionResults.forEach((result) => {
          if (result.status === "fulfilled") {
            combined.push(...getList(result.value, "executions"));
          }
        });

        const uniqueExecutions = Array.from(
          new Map(
            combined.map((item, index) => [
              String(getId(item) || `execution-${index}`),
              item,
            ])
          ).values()
        );

        setExecutions(uniqueExecutions);

        setHealth(
          healthResult.status === "fulfilled"
            ? healthResult.value
            : null
        );
      } catch (err) {
        setError(err.message || "Unable to load your dashboard.");
      } finally {
        setLoading(false);
        setRefreshing(false);
      }
    },
    [apiRequest, token, historyStorageKey]
  );

  useEffect(() => {
    loadDashboard();

    const interval = window.setInterval(() => {
      loadDashboard(true);
    }, 30000);

    return () => window.clearInterval(interval);
  }, [loadDashboard]);

  useEffect(() => {
    if (!success) return;

    const timer = window.setTimeout(() => setSuccess(""), 4000);
    return () => window.clearTimeout(timer);
  }, [success]);

  useEffect(() => {
    if (!showCreateModal && !selectedExecution) return;

    const handleEscape = (event) => {
      if (event.key === "Escape") {
        if (showCreateModal && !creating) setShowCreateModal(false);
        if (selectedExecution) setSelectedExecution(null);
      }
    };

    window.addEventListener("keydown", handleEscape);
    return () => window.removeEventListener("keydown", handleEscape);
  }, [showCreateModal, selectedExecution, creating]);

  const filteredWorkflows = useMemo(() => {
    const query = search.trim().toLowerCase();
    if (!query) return workflows;

    return workflows.filter((workflow) =>
      [workflow.name, workflow.description, workflow.status]
        .filter(Boolean)
        .some((value) => String(value).toLowerCase().includes(query))
    );
  }, [workflows, search]);

  const runningExecutions = executions.filter((item) =>
    ["RUNNING", "IN_PROGRESS", "PROCESSING"].includes(getStatus(item))
  );

  const successfulExecutions = executions.filter((item) =>
    ["COMPLETED", "SUCCESS", "SUCCEEDED"].includes(getStatus(item))
  );

  const failedExecutions = executions.filter((item) =>
    ["FAILED", "ERROR", "CANCELLED"].includes(getStatus(item))
  );

  const recentExecutions = useMemo(
    () =>
      [...executions].sort(
        (a, b) =>
          new Date(getExecutionDate(b)).getTime() -
          new Date(getExecutionDate(a)).getTime()
      ),
    [executions]
  );

  const visibleExecutions = useMemo(() => {
    if (executionFilter === "ALL") return recentExecutions;

    return recentExecutions.filter(
      (item) => getStatus(item) === executionFilter
    );
  }, [recentExecutions, executionFilter]);

  const allTasks = workflows.flatMap((workflow) => {
    const workflowTasks = Array.isArray(workflow.tasks)
      ? workflow.tasks
      : [];

    return workflowTasks.map((task) => ({
      ...task,
      workflowName: getWorkflowName(workflow),
      workflowTasks,
    }));
  });

  const createWorkflow = async (payload) => {
    setCreating(true);
    setError("");

    try {
      await apiRequest("/api/workflows", {
        method: "POST",
        token,
        body: payload,
      });

      setShowCreateModal(false);
      setSuccess("Workflow created successfully.");
      await loadDashboard(true);
    } catch (err) {
      setError(err.message || "Could not create workflow.");
    } finally {
      setCreating(false);
    }
  };

  const executeWorkflow = async (workflow) => {
    const id = getId(workflow);

    if (!id) {
      setError("This workflow does not have a valid ID.");
      return;
    }

    setExecutingId(id);
    setError("");

    try {
      await apiRequest(
        `/api/workflows/${encodeURIComponent(id)}/execute`,
        { method: "POST", token }
      );

      setSuccess(`${getWorkflowName(workflow)} execution started.`);
      await loadDashboard(true);
    } catch (err) {
      setError(err.message || "Unable to execute workflow.");
    } finally {
      setExecutingId(null);
    }
  };

  const deleteWorkflow = async (workflow) => {
    const id = getId(workflow);

    if (!id) {
      setError("This workflow does not have a valid ID.");
      return;
    }

    const confirmed = window.confirm(
      `Delete "${getWorkflowName(workflow)}"?\n\nThis workflow will disappear from your active workflows. Its existing execution history will be retained.`
    );

    if (!confirmed) return;

    setDeletingId(id);
    setError("");

    try {
      await apiRequest(
        `/api/workflows/${encodeURIComponent(id)}`,
        {
          method: "DELETE",
          token,
        }
      );

      setSuccess(`"${getWorkflowName(workflow)}" was deleted.`);
      await loadDashboard(true);
    } catch (err) {
      setError(err.message || "Unable to delete workflow.");
    } finally {
      setDeletingId(null);
    }
  };

  const changePage = (page) => {
    setActivePage(page);
    setMobileMenuOpen(false);
    setSearch("");
    setExecutionFilter("ALL");
  };

  const pageTitle =
    navigation.find((item) => item.id === activePage)?.label || "Overview";

  const renderExecutionFilter = () => (
    <div className="execution-filters">
      {[
        ["ALL", "All"],
        ["RUNNING", "Running"],
        ["COMPLETED", "Completed"],
        ["FAILED", "Failed"],
      ].map(([value, label]) => (
        <button
          key={value}
          type="button"
          className={
            executionFilter === value
              ? "filter-chip active"
              : "filter-chip"
          }
          onClick={() => setExecutionFilter(value)}
        >
          {label}
          {value === "ALL" && <span>{executions.length}</span>}
        </button>
      ))}
    </div>
  );

  const pageDescriptions = {
    overview: "Your automation activity at a glance.",
    workflows: "Build, organize and run your automated processes.",
    executions: "Track the status of your workflow runs.",
    tasks: "Review the tasks configured in your workflows.",
    history: "Review previously recorded workflow executions.",
    settings: "Your account and workspace information.",
  };

  return (
    <div className="dashboard-shell">
      <aside className={`sidebar ${mobileMenuOpen ? "sidebar-open" : ""}`}>
        <div className="sidebar-brand">
          <div className="sidebar-brand-icon"><Workflow size={22} /></div>

          <div className="sidebar-brand-copy">
            <strong>FlowPilot</strong>
            <span>WORKSPACE</span>
          </div>

          <button
            className="sidebar-close"
            type="button"
            onClick={() => setMobileMenuOpen(false)}
            aria-label="Close navigation"
          >
            <X size={20} />
          </button>
        </div>

        <div className="workspace-selector">
          <div className="workspace-avatar">F</div>

          <div className="workspace-copy">
            <strong>{user.workspaceName || "My Workspace"}</strong>
            <span>Personal workspace</span>
          </div>

          <ChevronRight size={16} />
        </div>

        <div className="sidebar-section-label">WORKSPACE</div>

        <nav className="sidebar-nav" aria-label="Main navigation">
          {navigation.map((item) => {
            const Icon = item.icon;

            return (
              <button
                type="button"
                key={item.id}
                className={
                  activePage === item.id ? "nav-item active" : "nav-item"
                }
                onClick={() => changePage(item.id)}
              >
                <Icon size={18} />
                <span>{item.label}</span>

                {item.id === "executions" &&
                  runningExecutions.length > 0 && (
                    <span className="nav-count">
                      {runningExecutions.length}
                    </span>
                  )}
              </button>
            );
          })}
        </nav>

        <div className="sidebar-bottom">
          <div className="sidebar-help">
            <div className="help-icon"><CircleHelp size={19} /></div>
            <strong>Need assistance?</strong>
            <p>Manage your workflows from one place.</p>
          </div>

          <div className="sidebar-version">
            <span className="version-dot" />
            FlowPilot workspace
          </div>
        </div>
      </aside>

      {mobileMenuOpen && (
        <button
          type="button"
          className="mobile-backdrop"
          onClick={() => setMobileMenuOpen(false)}
          aria-label="Close menu"
        />
      )}

      <main className="dashboard-main">
        <header className="dashboard-topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="mobile-menu-button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation"
            >
              <Menu size={21} />
            </button>

            <div className="topbar-heading">
              <span className="breadcrumb">
                WORKSPACE <ChevronRight size={12} /> {pageTitle.toUpperCase()}
              </span>
              <h1>{pageTitle}</h1>
            </div>
          </div>

          <div className="topbar-actions">
            <div className="topbar-secure">
              <ShieldCheck size={15} />
              <span>Secure session</span>
            </div>

            <button
              type="button"
              className="icon-button refresh-button"
              onClick={() => loadDashboard(true)}
              disabled={refreshing}
              title="Refresh dashboard"
              aria-label="Refresh dashboard"
            >
              <RefreshCw
                size={17}
                className={refreshing ? "spin-icon" : ""}
              />
            </button>

            <div className="topbar-user">
              <div className="topbar-avatar">
                {(user.fullName || "U").charAt(0).toUpperCase()}
              </div>

              <div className="topbar-user-copy">
                <strong>{user.fullName || "User"}</strong>
                <span>{user.email}</span>
              </div>
            </div>

            <button
              type="button"
              className="logout-button"
              onClick={onLogout}
              title="Sign out"
            >
              <LogOut size={16} />
              <span>Sign out</span>
            </button>
          </div>
        </header>

        <div className="dashboard-content">
          {error && (
            <div className="notification notification-error" role="alert">
              <AlertCircle size={17} />
              <span>{error}</span>
              <button
                type="button"
                onClick={() => setError("")}
                aria-label="Dismiss error"
              >
                <X size={16} />
              </button>
            </div>
          )}

          {success && (
            <div className="notification notification-success" role="status">
              <CheckCircle2 size={17} />
              <span>{success}</span>
              <button
                type="button"
                onClick={() => setSuccess("")}
                aria-label="Dismiss message"
              >
                <X size={16} />
              </button>
            </div>
          )}

          {!loading && (
            <div className="content-intro">
              <div>
                <span className="content-kicker">WORKSPACE</span>
                <p>{pageDescriptions[activePage]}</p>
              </div>

              {activePage === "overview" && (
                <button
                  type="button"
                  className="primary-button"
                  onClick={() => setShowCreateModal(true)}
                >
                  <Plus size={17} />
                  Create workflow
                </button>
              )}
            </div>
          )}

          {loading ? (
            <div className="dashboard-loading">
              <LoaderCircle className="spin-icon" size={30} />
              <p>Loading your workspace...</p>
            </div>
          ) : (
            <>
              {/* OVERVIEW */}

              {activePage === "overview" && (
                <>
                  <section className="stats-grid">
                    <StatCard
                      icon={Workflow}
                      label="Total workflows"
                      value={workflows.length}
                      description="Active workflows in your workspace"
                      onClick={() => changePage("workflows")}
                    />

                    <StatCard
                      icon={Activity}
                      label="Total executions"
                      value={executions.length}
                      description="Recorded executions"
                      onClick={() => changePage("executions")}
                    />

                    <StatCard
                      icon={CheckCircle2}
                      label="Successful"
                      value={successfulExecutions.length}
                      description="Completed successfully"
                      onClick={() => {
                        setActivePage("executions");
                        setExecutionFilter("COMPLETED");
                      }}
                    />

                    <StatCard
                      icon={Zap}
                      label="Currently running"
                      value={runningExecutions.length}
                      description="Active executions"
                      onClick={() => {
                        setActivePage("executions");
                        setExecutionFilter("RUNNING");
                      }}
                    />
                  </section>

                  <section className="dashboard-grid">
                    <div className="panel workflow-panel">
                      <div className="panel-heading">
                        <div>
                          <h3>Your workflows</h3>
                          <p>Manage your automated processes.</p>
                        </div>

                        <button
                          type="button"
                          className="text-button"
                          onClick={() => changePage("workflows")}
                        >
                          View all <ArrowUpRight size={15} />
                        </button>
                      </div>

                      {workflows.length === 0 ? (
                        <EmptyState
                          icon={Workflow}
                          title="No workflows yet"
                          description="Create your first workflow to get started."
                          action={
                            <button
                              className="primary-button"
                              type="button"
                              onClick={() => setShowCreateModal(true)}
                            >
                              <Plus size={16} />
                              Create workflow
                            </button>
                          }
                        />
                      ) : (
                        <div className="workflow-list">
                          {workflows.slice(0, 5).map((workflow, index) => (
                            <div
                              className="workflow-list-item"
                              key={getId(workflow) || index}
                            >
                              <div className="workflow-symbol">
                                <Workflow size={19} />
                              </div>

                              <div className="workflow-item-info">
                                <strong>{getWorkflowName(workflow)}</strong>
                                <span>
                                  {workflow.description ||
                                    `${workflow.tasks?.length || 0} tasks`}
                                </span>
                              </div>

                              <button
                                type="button"
                                className="icon-button"
                                onClick={() => executeWorkflow(workflow)}
                                disabled={executingId === getId(workflow)}
                                title="Execute workflow"
                                aria-label={`Execute ${getWorkflowName(workflow)}`}
                              >
                                {executingId === getId(workflow) ? (
                                  <LoaderCircle
                                    size={17}
                                    className="spin-icon"
                                  />
                                ) : (
                                  <Play size={16} />
                                )}
                              </button>
                            </div>
                          ))}
                        </div>
                      )}
                    </div>

                    <div className="panel system-panel">
                      <div className="panel-heading">
                        <div>
                          <h3>System overview</h3>
                          <p>Backend health information.</p>
                        </div>
                        <Server size={20} className="panel-heading-icon" />
                      </div>

                      <div className="system-status">
                        <div className="system-status-icon">
                          <Activity size={21} />
                        </div>

                        <div>
                          <strong>{health?.status || "Unavailable"}</strong>
                          <span>Application health</span>
                        </div>

                        <span
                          className={`health-indicator ${
                            health?.status === "UP"
                              ? "health-up"
                              : "health-down"
                          }`}
                        />
                      </div>

                      <div className="system-detail">
                        <span>Backend endpoint</span>
                        <strong>Spring Boot API</strong>
                      </div>

                      <div className="system-detail">
                        <span>Authentication</span>
                        <strong className="blue-text">
                          <ShieldCheck size={14} />
                          JWT protected
                        </strong>
                      </div>

                      <div className="system-detail">
                        <span>Failed executions</span>
                        <strong>{failedExecutions.length}</strong>
                      </div>

                      <div className="system-note">
                        Health information is retrieved from the backend.
                      </div>
                    </div>
                  </section>

                  <section className="panel">
                    <div className="panel-heading">
                      <div>
                        <h3>Recent executions</h3>
                        <p>Latest workflow activity.</p>
                      </div>

                      <button
                        type="button"
                        className="text-button"
                        onClick={() => changePage("history")}
                      >
                        View history <ArrowUpRight size={15} />
                      </button>
                    </div>

                    <ExecutionTable
                      executions={recentExecutions.slice(0, 8)}
                      onSelect={setSelectedExecution}
                    />
                  </section>
                </>
              )}

              {/* WORKFLOWS */}

              {activePage === "workflows" && (
                <section>
                  <div className="page-heading">
                    <div>
                      <h2>All workflows</h2>
                      <p>
                        Organize and run the processes in this workspace.
                      </p>
                    </div>

                    <button
                      type="button"
                      className="primary-button"
                      onClick={() => setShowCreateModal(true)}
                    >
                      <Plus size={17} />
                      New workflow
                    </button>
                  </div>

                  <div className="toolbar">
                    <div className="search-box">
                      <Search size={17} />
                      <input
                        placeholder="Search workflows..."
                        value={search}
                        onChange={(event) => setSearch(event.target.value)}
                        aria-label="Search workflows"
                      />

                      {search && (
                        <button
                          type="button"
                          className="search-clear"
                          onClick={() => setSearch("")}
                          aria-label="Clear search"
                        >
                          <X size={15} />
                        </button>
                      )}
                    </div>

                    <span className="result-count">
                      {filteredWorkflows.length} of {workflows.length} workflows
                    </span>
                  </div>

                  {filteredWorkflows.length === 0 ? (
                    <EmptyState
                      icon={Workflow}
                      title={
                        search ? "No matching workflows" : "No workflows yet"
                      }
                      description={
                        search
                          ? "Try another search term."
                          : "Create a workflow to get started."
                      }
                      action={
                        search ? (
                          <button
                            type="button"
                            className="secondary-button"
                            onClick={() => setSearch("")}
                          >
                            Clear search
                          </button>
                        ) : (
                          <button
                            type="button"
                            className="primary-button"
                            onClick={() => setShowCreateModal(true)}
                          >
                            <Plus size={16} />
                            Create workflow
                          </button>
                        )
                      }
                    />
                  ) : (
                    <div className="workflow-cards">
                      {filteredWorkflows.map((workflow, index) => (
                        <div
                          className="workflow-card"
                          key={getId(workflow) || index}
                        >
                          <div className="workflow-card-top">
                            <div className="workflow-symbol large">
                              <Workflow size={22} />
                            </div>
                            <StatusBadge status={workflow.status || "READY"} />
                          </div>

                          <h3>{getWorkflowName(workflow)}</h3>

                          <p>
                            {workflow.description || "No description provided."}
                          </p>

                          <div className="workflow-card-meta">
                            <span>
                              <ListTodo size={15} />
                              {workflow.tasks?.length || 0} tasks
                            </span>

                            <span>
                              <Clock3 size={15} />
                              {formatDate(
                                workflow.createdAt || workflow.updatedAt
                              )}
                            </span>
                          </div>

                          <div
                            className="workflow-card-actions"
                            style={{
                              display: "flex",
                              gap: 9,
                              flexWrap: "wrap",
                            }}
                          >
                            <button
                              type="button"
                              className="primary-button"
                              onClick={() => executeWorkflow(workflow)}
                              disabled={
                                executingId === getId(workflow) ||
                                deletingId === getId(workflow)
                              }
                            >
                              {executingId === getId(workflow) ? (
                                <LoaderCircle
                                  size={16}
                                  className="spin-icon"
                                />
                              ) : (
                                <Play size={16} />
                              )}

                              {executingId === getId(workflow)
                                ? "Starting..."
                                : "Execute"}
                            </button>

                            <button
                              type="button"
                              className="secondary-button"
                              onClick={() => deleteWorkflow(workflow)}
                              disabled={
                                deletingId === getId(workflow) ||
                                executingId === getId(workflow)
                              }
                              title="Delete workflow"
                              aria-label={`Delete ${getWorkflowName(workflow)}`}
                              style={{
                                color: "#B42318",
                                borderColor: "#FDA29B",
                              }}
                            >
                              {deletingId === getId(workflow) ? (
                                <LoaderCircle
                                  size={16}
                                  className="spin-icon"
                                />
                              ) : (
                                <Trash2 size={16} />
                              )}
                              {deletingId === getId(workflow)
                                ? "Deleting..."
                                : "Delete"}
                            </button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </section>
              )}

              {/* EXECUTIONS */}

              {activePage === "executions" && (
                <section>
                  <section className="stats-grid compact-stats">
                    <StatCard
                      icon={Activity}
                      label="Running"
                      value={runningExecutions.length}
                      description="Currently processing"
                    />
                    <StatCard
                      icon={CheckCircle2}
                      label="Completed"
                      value={successfulExecutions.length}
                      description="Successful executions"
                    />
                    <StatCard
                      icon={XCircle}
                      label="Failed"
                      value={failedExecutions.length}
                      description="Failed executions"
                    />
                  </section>

                  <div className="panel">
                    <div className="panel-heading">
                      <div>
                        <h3>Execution activity</h3>
                        <p>Execution records across your workflows.</p>
                      </div>
                    </div>

                    {renderExecutionFilter()}

                    <ExecutionTable
                      executions={visibleExecutions}
                      onSelect={setSelectedExecution}
                    />
                  </div>
                </section>
              )}

              {/* EXECUTION HISTORY */}

              {activePage === "history" && (
                <section className="panel">
                  <div className="panel-heading">
                    <div>
                      <h3>All recorded executions</h3>
                      <p>
                        {executions.length} execution records retrieved.
                      </p>
                    </div>
                  </div>

                  {renderExecutionFilter()}

                  <ExecutionTable
                    executions={visibleExecutions}
                    onSelect={setSelectedExecution}
                  />
                </section>
              )}

              {/* TASK MONITOR */}

              {activePage === "tasks" && (
                <section>
                  {allTasks.length === 0 ? (
                    <EmptyState
                      icon={ListTodo}
                      title="No tasks available"
                      description="Create a workflow and add tasks to see them here."
                      action={
                        <button
                          type="button"
                          className="primary-button"
                          onClick={() => setShowCreateModal(true)}
                        >
                          <Plus size={16} />
                          Create workflow
                        </button>
                      }
                    />
                  ) : (
                    <div className="panel">
                      <div className="panel-heading">
                        <div>
                          <h3>Configured tasks</h3>
                          <p>
                            {allTasks.length} tasks across your workflows.
                          </p>
                        </div>
                      </div>

                      <div className="data-table-wrap">
                        <table className="data-table">
                          <thead>
                            <tr>
                              <th>Task</th>
                              <th>Type</th>
                              <th>Workflow</th>
                              <th>Description</th>
                              <th>Depends on</th>
                              <th>Retries</th>
                            </tr>
                          </thead>

                          <tbody>
                            {allTasks.map((task, index) => (
                              <tr key={task.id || task.key || task.taskKey || index}>
                                <td>
                                  <strong>
                                    {task.name || task.key || task.taskKey || "Unnamed task"}
                                  </strong>
                                </td>

                                <td>
                                  <TaskTypeBadge type={task.type} />
                                </td>

                                <td>{task.workflowName}</td>

                                <td>{task.description || "—"}</td>

                                <td>
                                  <span className="task-dependency-display">
                                    {getTaskDependencies(
                                      task,
                                      task.workflowTasks
                                    )}
                                  </span>
                                </td>

                                <td>{task.maxRetries ?? "—"}</td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    </div>
                  )}
                </section>
              )}

              {/* SETTINGS */}

              {activePage === "settings" && (
                <section className="settings-grid">
                  <div className="panel settings-panel">
                    <div className="settings-heading">
                      <div className="settings-icon">
                        <ShieldCheck size={20} />
                      </div>

                      <div>
                        <h3>Account information</h3>
                        <p>Your authenticated account details.</p>
                      </div>
                    </div>

                    <div className="settings-field">
                      <label>FULL NAME</label>
                      <strong>{user.fullName || "Not available"}</strong>
                    </div>

                    <div className="settings-field">
                      <label>EMAIL ADDRESS</label>
                      <strong>{user.email || "Not available"}</strong>
                    </div>

                    <div className="settings-field">
                      <label>AUTHENTICATION</label>
                      <strong className="blue-text">
                        <ShieldCheck size={15} />
                        JWT authenticated
                      </strong>
                    </div>
                  </div>

                  <div className="panel settings-panel">
                    <div className="settings-heading">
                      <div className="settings-icon">
                        <Workflow size={20} />
                      </div>

                      <div>
                        <h3>Workspace</h3>
                        <p>Your current workspace details.</p>
                      </div>
                    </div>

                    <div className="settings-field">
                      <label>WORKSPACE NAME</label>
                      <strong>
                        {user.workspaceName || "My Workspace"}
                      </strong>
                    </div>

                    <div className="settings-field">
                      <label>WORKFLOW COUNT</label>
                      <strong>{workflows.length}</strong>
                    </div>

                    <div className="settings-field">
                      <label>EXECUTION COUNT</label>
                      <strong>{executions.length}</strong>
                    </div>
                  </div>

                  <div className="settings-note">
                    Account and workspace editing are not enabled here.
                    This page currently displays information returned by
                    the authentication and workflow APIs.
                  </div>
                </section>
              )}
            </>
          )}
        </div>

        <footer className="dashboard-footer">
          <span>© {new Date().getFullYear()} FlowPilot</span>
          <span>
            <ShieldCheck size={14} />
            Authenticated workspace
          </span>
        </footer>
      </main>

      {showCreateModal && (
        <WorkflowModal
          onClose={() => setShowCreateModal(false)}
          onCreate={createWorkflow}
          creating={creating}
        />
      )}

      {selectedExecution && (
        <ExecutionDetails
          execution={selectedExecution}
          onClose={() => setSelectedExecution(null)}
        />
      )}
    </div>
  );
}