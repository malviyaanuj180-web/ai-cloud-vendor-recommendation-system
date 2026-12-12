import { useEffect, useMemo, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import {
  CheckCircle2,
  Eye,
  EyeOff,
  Layers,
  Loader2,
  ShieldCheck,
  Sparkles,
  Wifi,
} from "lucide-react";
import { health, login, register } from "../api/client.js";
import "./Auth.css";

const DEMO_EMAIL = "demo@cloudwise.dev";
const DEMO_PASSWORD = "demo12345";
const REMEMBER_EMAIL_KEY = "cloudwiseRememberedEmail";

function getPasswordStrength(pw) {
  if (!pw) return { score: 0, label: "" };
  let score = 0;
  if (pw.length >= 8) score += 1;
  if (pw.length >= 12) score += 1;
  if (/[A-Z]/.test(pw) && /[a-z]/.test(pw)) score += 1;
  if (/\d/.test(pw) || /[^A-Za-z0-9]/.test(pw)) score += 1;
  const labels = ["", "Weak", "Fair", "Good", "Strong"];
  return { score, label: labels[score] };
}

export default function Auth({ onLogin }) {
  const location = useLocation();
  const navigate = useNavigate();
  const isSignup = location.pathname === "/signup";

  const [showPassword, setShowPassword] = useState(false);
  const [name, setName] = useState("");
  const [email, setEmail] = useState(() => {
    try {
      return localStorage.getItem(REMEMBER_EMAIL_KEY) || "";
    } catch {
      return "";
    }
  });
  const [rememberEmail, setRememberEmail] = useState(true);
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [serverStatus, setServerStatus] = useState("checking"); // checking | online | waking

  const strength = useMemo(() => getPasswordStrength(password), [password]);

  useEffect(() => {
    let cancelled = false;
    health()
      .then(() => {
        if (!cancelled) setServerStatus("online");
      })
      .catch(() => {
        if (!cancelled) setServerStatus("waking");
      });
    return () => {
      cancelled = true;
    };
  }, []);

  function clearErrors() {
    setError("");
    setFieldErrors({});
  }

  function getRedirectTarget() {
    const from = location.state?.from;
    if (
      from &&
      typeof from.pathname === "string" &&
      from.pathname !== "/login" &&
      from.pathname !== "/signup"
    ) {
      return `${from.pathname}${from.search || ""}${from.hash || ""}`;
    }
    return "/dashboard";
  }

  function validateClient(targetEmail, targetPassword, targetName) {
    const errors = {};
    if (isSignup && !targetName.trim()) {
      errors.name = "Please enter your full name.";
    }
    if (!targetEmail.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(targetEmail.trim())) {
      errors.email = "Please enter a valid email address.";
    }
    if (!targetPassword || targetPassword.length < 8) {
      errors.password = "Password must be at least 8 characters.";
    }
    return errors;
  }

  async function submitCredentials({ targetName, targetEmail, targetPassword, mode }) {
    setSubmitting(true);
    setError("");
    setFieldErrors({});

    try {
      const cleanEmail = targetEmail.trim().toLowerCase();
      const response =
        mode === "signup"
          ? await register({
              name: targetName.trim(),
              email: cleanEmail,
              password: targetPassword,
            })
          : await login({
              email: cleanEmail,
              password: targetPassword,
            });

      try {
        if (rememberEmail && cleanEmail !== DEMO_EMAIL) {
          localStorage.setItem(REMEMBER_EMAIL_KEY, cleanEmail);
        } else if (!rememberEmail) {
          localStorage.removeItem(REMEMBER_EMAIL_KEY);
        }
      } catch {
        // Ignore storage errors
      }

      const user = {
        id: response.id,
        name: response.name,
        email: response.email,
      };
      onLogin(user, response.token);
      navigate(getRedirectTarget(), { replace: true });
    } catch (err) {
      if (err?.fieldErrors) {
        setFieldErrors(err.fieldErrors);
      }
      setError(
        err?.isNetworkError
          ? "Server is waking up — free hosting can take ~40s on first request. Please click again in a few seconds."
          : err?.message || "Authentication failed. Please check your details and try again."
      );
    } finally {
      setSubmitting(false);
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    const clientErrors = validateClient(email, password, name);
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      return;
    }
    await submitCredentials({
      targetName: name,
      targetEmail: email,
      targetPassword: password,
      mode: isSignup ? "signup" : "login",
    });
  }

  async function handleDemoLogin() {
    setEmail(DEMO_EMAIL);
    setPassword(DEMO_PASSWORD);
    await submitCredentials({
      targetName: "",
      targetEmail: DEMO_EMAIL,
      targetPassword: DEMO_PASSWORD,
      mode: "login",
    });
  }

  return (
    <main className="auth-page">
      <div className="auth-shell">
        <aside className="auth-showcase">
          <Link to="/" className="auth-showcase-brand">
            <span className="auth-cloud">☁</span>
            <span>
              Cloud<strong>Wise</strong>
            </span>
          </Link>

          <h2>Smarter cloud architecture &amp; FinOps decisions in seconds.</h2>
          <p className="auth-showcase-sub">
            Compare 8 global cloud providers with deterministic cost math, multi-cloud
            split-stack optimization, and an interactive AI Cloud Architect chatbot.
          </p>

          <ul className="auth-showcase-list">
            <li>
              <Sparkles size={18} />
              <div>
                <strong>AI Cloud Architect Chatbot</strong>
                <span>Design layered architectures &amp; iterate in plain English</span>
              </div>
            </li>
            <li>
              <Layers size={18} />
              <div>
                <strong>Multi-Cloud FinOps Lab</strong>
                <span>Split-stack optimizer + 10x Bill-Shock stress simulator</span>
              </div>
            </li>
            <li>
              <ShieldCheck size={18} />
              <div>
                <strong>Saved Workspace &amp; History</strong>
                <span>Your runs, bookmarks, currency &amp; Terraform exports stay synced</span>
              </div>
            </li>
          </ul>
        </aside>

        <section className="auth-card">
          <div className="auth-card-top">
            <Link to="/" className="auth-brand auth-brand-mobile">
              <span className="auth-cloud">☁</span>
              Cloud<span>Wise</span>
            </Link>

            <span className={`auth-server-pill is-${serverStatus}`}>
              <Wifi size={12} />
              {serverStatus === "online"
                ? "Server ready"
                : serverStatus === "waking"
                ? "Waking server…"
                : "Connecting…"}
            </span>
          </div>

          <h1>{isSignup ? "Create your account" : "Welcome back"}</h1>
          <p className="auth-subtitle">
            {isSignup
              ? "Save your recommendations, AI chats, and Terraform blueprints."
              : "Log in to access your saved cloud recommendations and history."}
          </p>

          {error && (
            <div className="auth-alert" role="alert">
              {error}
            </div>
          )}

          <form
            onSubmit={handleSubmit}
            className="auth-form"
            method="post"
            autoComplete="on"
            noValidate
          >
            {isSignup && (
              <label htmlFor="auth-name" className={fieldErrors.name ? "has-error" : ""}>
                Full name
                <input
                  id="auth-name"
                  name="name"
                  type="text"
                  placeholder="Enter your full name"
                  value={name}
                  onChange={(e) => {
                    setName(e.target.value);
                    if (fieldErrors.name) setFieldErrors((prev) => ({ ...prev, name: "" }));
                  }}
                  autoComplete="name"
                  disabled={submitting}
                  required
                />
                {fieldErrors.name && (
                  <span className="auth-field-error">{fieldErrors.name}</span>
                )}
              </label>
            )}

            <label htmlFor="auth-email" className={fieldErrors.email ? "has-error" : ""}>
              Email address
              <input
                id="auth-email"
                name="email"
                type="email"
                placeholder="you@example.com"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  if (fieldErrors.email) setFieldErrors((prev) => ({ ...prev, email: "" }));
                }}
                autoComplete="username"
                disabled={submitting}
                required
              />
              {fieldErrors.email && (
                <span className="auth-field-error">{fieldErrors.email}</span>
              )}
            </label>

            <label
              htmlFor="auth-password"
              className={fieldErrors.password ? "has-error" : ""}
            >
              Password
              <div className="password-field">
                <input
                  id="auth-password"
                  name="password"
                  type={showPassword ? "text" : "password"}
                  placeholder={isSignup ? "Minimum 8 characters" : "Enter your password"}
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    if (fieldErrors.password)
                      setFieldErrors((prev) => ({ ...prev, password: "" }));
                  }}
                  autoComplete={isSignup ? "new-password" : "current-password"}
                  minLength={8}
                  disabled={submitting}
                  required
                />
                <button
                  type="button"
                  className="password-toggle"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? "Hide password" : "Show password"}
                  disabled={submitting}
                >
                  {showPassword ? <Eye size={20} /> : <EyeOff size={20} />}
                </button>
              </div>
              {fieldErrors.password ? (
                <span className="auth-field-error">{fieldErrors.password}</span>
              ) : (
                isSignup && (
                  <div className="auth-strength-wrap">
                    <div className="auth-strength-bars">
                      {[1, 2, 3, 4].map((lvl) => (
                        <span
                          key={lvl}
                          className={`auth-strength-bar ${
                            strength.score >= lvl ? `level-${strength.score}` : ""
                          }`}
                        />
                      ))}
                    </div>
                    <span className="auth-field-hint">
                      {strength.label
                        ? `Strength: ${strength.label}`
                        : "Use at least 8 characters."}
                    </span>
                  </div>
                )
              )}
            </label>

            <label className="auth-remember-row">
              <input
                type="checkbox"
                checked={rememberEmail}
                onChange={(e) => setRememberEmail(e.target.checked)}
                disabled={submitting}
              />
              <span>Remember my email on this device</span>
            </label>

            <button className="auth-primary" type="submit" disabled={submitting}>
              {submitting ? (
                <span className="auth-loading-row">
                  <Loader2 size={17} className="auth-spin" />
                  {isSignup ? "Creating account…" : "Logging in…"}
                </span>
              ) : (
                `${isSignup ? "Create account" : "Log in"} →`
              )}
            </button>
          </form>

          {!isSignup && (
            <div className="auth-demo-box">
              <div className="auth-demo-info">
                <span className="auth-demo-title">
                  <CheckCircle2 size={14} /> Instant Demo Access
                </span>
                <small>
                  <code>{DEMO_EMAIL}</code> / <code>{DEMO_PASSWORD}</code>
                </small>
              </div>
              <button
                type="button"
                className="auth-demo-button"
                onClick={handleDemoLogin}
                disabled={submitting}
              >
                One-click Demo
              </button>
            </div>
          )}

          <p className="auth-switch">
            {isSignup ? "Already have an account?" : "Don't have an account?"}{" "}
            <Link
              to={isSignup ? "/login" : "/signup"}
              state={location.state}
              onClick={clearErrors}
            >
              {isSignup ? "Log in" : "Sign up"}
            </Link>
          </p>

          <Link to="/" className="auth-back">
            ← Back to home
          </Link>
        </section>
      </div>
    </main>
  );
}
