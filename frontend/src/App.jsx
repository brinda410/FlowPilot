import { useCallback, useEffect, useState } from "react";
import "bootstrap/dist/css/bootstrap.min.css";

import {
  Workflow,
  ShieldCheck,
  LockKeyhole,
  Zap,
  Activity,
  Eye,
  EyeOff,
  ArrowRight,
  LoaderCircle,
  Mail,
  User,
  CheckCircle2,
} from "lucide-react";

import Dashboard from "./Dashboard";
import "./App.css";

// VITE_API_URL wins everywhere; in local dev it falls back to the
// backend's default port (server.port=${PORT:8080}).
const API_BASE = (
  import.meta.env.VITE_API_URL ||
  (import.meta.env.DEV ? "http://localhost:8080" : "")
).replace(/\/+$/, "");

const TOKEN_KEY = "flowpilot_access_token";

export const isValidGmail = (email) =>
  /^[a-zA-Z0-9._%+-]+@gmail\.com$/i.test(email.trim());

export async function apiRequest(
  path,
  { method = "GET", token, body } = {}
) {
  const headers = {
    Accept: "application/json",
  };

  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  let response;

  try {
    response = await fetch(`${API_BASE}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new Error(
      "Unable to connect to FlowPilot's server. Check that your backend is running."
    );
  }

  const text = await response.text();

  let data = {};

  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = { message: text };
    }
  }

  if (!response.ok) {
    throw new Error(
      data.message ||
        data.error ||
        data.detail ||
        `Request failed with status ${response.status}.`
    );
  }

  return data;
}

function normalizeUser(data, accessToken) {
  const source =
    data?.user ||
    data?.data?.user ||
    data?.data ||
    data;

  return {
    ...source,
    accessToken,
    fullName:
      source?.fullName ||
      source?.name ||
      source?.username ||
      "User",
    email: source?.email || "",
    workspaceName: source?.workspaceName || "My Workspace",
  };
}

function AuthPage({ onAuthenticated }) {
  const [mode, setMode] = useState("login");
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const isRegister = mode === "register";

  const changeMode = (nextMode) => {
    if (loading) return;

    setMode(nextMode);
    setError("");
    setSuccess("");
    setPassword("");
    setShowPassword(false);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError("");
    setSuccess("");

    if (isRegister && !fullName.trim()) {
      setError("Please enter your full name.");
      return;
    }

    if (!isValidGmail(email)) {
      setError("Please use a valid Gmail address.");
      return;
    }

    if (password.length < 8) {
      setError("Your password must contain at least 8 characters.");
      return;
    }

    setLoading(true);

    try {
      if (isRegister) {
        await apiRequest("/api/auth/register", {
          method: "POST",
          body: {
            fullName: fullName.trim(),
            email: email.trim().toLowerCase(),
            password,
          },
        });

        setMode("login");
        setPassword("");
        setShowPassword(false);
        setSuccess(
          "Your account has been created. You can now sign in."
        );

        return;
      }

      const data = await apiRequest("/api/auth/login", {
        method: "POST",
        body: {
          email: email.trim().toLowerCase(),
          password,
        },
      });

      const accessToken =
        data?.accessToken ||
        data?.data?.accessToken ||
        data?.token;

      if (!accessToken) {
        throw new Error("The server did not return an access token.");
      }

      sessionStorage.setItem(TOKEN_KEY, accessToken);
      onAuthenticated(normalizeUser(data, accessToken));
    } catch (err) {
      setError(err.message || "Authentication failed.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-page">
      <header className="auth-header">
        <a href="/" className="brand" aria-label="FlowPilot home">
          <span className="brand-icon">
            <Workflow size={22} />
          </span>
          <span>FlowPilot</span>
        </a>

        <div className="auth-header-caption">
          <ShieldCheck size={16} />
          <span>SECURE WORKFLOW AUTOMATION</span>
        </div>
      </header>

      <main className="auth-main">
        <div className="auth-layout">
          <section className="auth-hero">
            <div className="hero-pill">
              <span className="status-dot" />
              YOUR WORKSPACE, UNDER CONTROL
            </div>

            <h1>
              Automate work.
              <br />
              <span>Stay in control.</span>
            </h1>

            <p className="auth-description">
              Build and manage workflows, monitor executions, and keep
              your processes organized from one workspace.
            </p>

            <div className="hero-features">
              <div className="hero-feature">
                <div className="feature-icon">
                  <Workflow size={19} />
                </div>
                <div>
                  <strong>Workflow management</strong>
                  <span>Organize your automated processes.</span>
                </div>
              </div>

              <div className="hero-feature">
                <div className="feature-icon">
                  <Activity size={19} />
                </div>
                <div>
                  <strong>Execution monitoring</strong>
                  <span>Keep track of workflow activity.</span>
                </div>
              </div>

              <div className="hero-feature">
                <div className="feature-icon">
                  <ShieldCheck size={19} />
                </div>
                <div>
                  <strong>Protected access</strong>
                  <span>Access your authenticated workspace.</span>
                </div>
              </div>
            </div>

            <div className="hero-bottom">
              <div className="hero-bottom-icon">
                <Zap size={17} />
              </div>
              <span>
                One workspace for your automation operations.
              </span>
            </div>
          </section>

          <section className="auth-card">
            <div className="auth-card-top">
              <div className="auth-card-icon">
                <LockKeyhole size={22} />
              </div>

              <span className="auth-eyebrow">
                {isRegister ? "GET STARTED" : "WELCOME BACK"}
              </span>

              <h2>
                {isRegister ? "Create your account" : "Sign in"}
              </h2>

              <p className="auth-subtitle">
                {isRegister
                  ? "Create an account to access your workspace."
                  : "Enter your credentials to continue to FlowPilot."}
              </p>
            </div>

            <div className="auth-tabs">
              <button
                type="button"
                className={!isRegister ? "active" : ""}
                onClick={() => changeMode("login")}
                disabled={loading}
              >
                Sign in
              </button>

              <button
                type="button"
                className={isRegister ? "active" : ""}
                onClick={() => changeMode("register")}
                disabled={loading}
              >
                Create account
              </button>
            </div>

            <form className="auth-form" onSubmit={handleSubmit}>
              {isRegister && (
                <div className="form-field">
                  <label htmlFor="fullName">FULL NAME</label>
                  <div className="input-wrapper">
                    <User size={18} />
                    <input
                      id="fullName"
                      type="text"
                      placeholder="Your full name"
                      value={fullName}
                      onChange={(event) =>
                        setFullName(event.target.value)
                      }
                      maxLength={100}
                      autoComplete="name"
                      required
                    />
                  </div>
                </div>
              )}

              <div className="form-field">
                <label htmlFor="email">GMAIL ADDRESS</label>
                <div className="input-wrapper">
                  <Mail size={18} />
                  <input
                    id="email"
                    type="email"
                    placeholder="you@gmail.com"
                    value={email}
                    onChange={(event) =>
                      setEmail(event.target.value)
                    }
                    autoComplete="email"
                    required
                  />
                </div>
              </div>

              <div className="form-field">
                <label htmlFor="password">PASSWORD</label>
                <div className="input-wrapper">
                  <LockKeyhole size={18} />
                  <input
                    id="password"
                    type={showPassword ? "text" : "password"}
                    placeholder="Enter your password"
                    value={password}
                    onChange={(event) =>
                      setPassword(event.target.value)
                    }
                    autoComplete={
                      isRegister ? "new-password" : "current-password"
                    }
                    required
                  />

                  <button
                    type="button"
                    className="password-toggle"
                    onClick={() =>
                      setShowPassword((previous) => !previous)
                    }
                    aria-label={
                      showPassword ? "Hide password" : "Show password"
                    }
                  >
                    {showPassword ? (
                      <EyeOff size={18} />
                    ) : (
                      <Eye size={18} />
                    )}
                  </button>
                </div>

                {isRegister && (
                  <span className="field-hint">
                    Use at least 8 characters.
                  </span>
                )}
              </div>

              {error && (
                <div className="auth-error" role="alert">
                  {error}
                </div>
              )}

              {success && (
                <div className="auth-success" role="status">
                  <CheckCircle2 size={17} />
                  <span>{success}</span>
                </div>
              )}

              <button
                type="submit"
                className="auth-submit"
                disabled={loading}
              >
                {loading ? (
                  <>
                    <LoaderCircle size={18} className="spin-icon" />
                    Please wait...
                  </>
                ) : (
                  <>
                    {isRegister ? "Create account" : "Sign in"}
                    <ArrowRight size={18} />
                  </>
                )}
              </button>
            </form>

            <div className="auth-security">
              <ShieldCheck size={16} />
              <span>Your connection is protected.</span>
            </div>
          </section>
        </div>
      </main>

      <footer className="auth-footer">
        <span>© {new Date().getFullYear()} FlowPilot</span>
        <span>Workflow automation workspace</span>
      </footer>
    </div>
  );
}

export default function App() {
  const [user, setUser] = useState(null);
  const [checkingSession, setCheckingSession] = useState(true);

  const restoreSession = useCallback(async () => {
    const token = sessionStorage.getItem(TOKEN_KEY);

    if (!token) {
      setCheckingSession(false);
      return;
    }

    try {
      const data = await apiRequest("/api/auth/me", { token });
      setUser(normalizeUser(data, token));
    } catch {
      sessionStorage.removeItem(TOKEN_KEY);
      setUser(null);
    } finally {
      setCheckingSession(false);
    }
  }, []);

  useEffect(() => {
    restoreSession();
  }, [restoreSession]);

  const logout = () => {
    sessionStorage.removeItem(TOKEN_KEY);
    setUser(null);
  };

  if (checkingSession) {
    return (
      <div className="loading-screen">
        <div className="loading-brand">
          <span className="brand-icon">
            <Workflow size={23} />
          </span>
          <strong>FlowPilot</strong>
        </div>

        <LoaderCircle size={27} className="spin-icon" />
        <p>Preparing your workspace...</p>
      </div>
    );
  }

  if (!user) {
    return <AuthPage onAuthenticated={setUser} />;
  }

  return (
    <Dashboard
      user={user}
      onLogout={logout}
      apiRequest={apiRequest}
    />
  );
}