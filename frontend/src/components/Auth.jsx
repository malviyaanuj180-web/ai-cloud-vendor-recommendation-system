import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { Eye, EyeOff, Loader2, Sparkles } from "lucide-react";
import { login, register } from "../api/client.js";
import "./Auth.css";

const DEMO_EMAIL = "demo@cloudwise.dev";
const DEMO_PASSWORD = "demo12345";

export default function Auth({ onLogin }) {
  const location = useLocation();
  const navigate = useNavigate();
  const isSignup = location.pathname === "/signup";

  const [showPassword, setShowPassword] = useState(false);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});

  function clearErrors() {
    setError("");
    setFieldErrors({});
  }

  function getRedirectTarget() {
    const from = location.state?.from;
    if (from && typeof from.pathname === "string" && from.pathname !== "/login" && from.pathname !== "/signup") {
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
      const response =
        mode === "signup"
          ? await register({
              name: targetName.trim(),
              email: targetEmail.trim(),
              password: targetPassword,
            })
          : await login({
              email: targetEmail.trim(),
              password: targetPassword,
            });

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
          ? "Backend is waking up — free hosting can take ~50s. Please try again in a moment."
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
      <section className="auth-card">
        <Link to="/" className="auth-brand">
          <span className="auth-cloud">☁</span>
          Cloud<span>Wise</span>
        </Link>

        <h1>{isSignup ? "Create your account" : "Welcome back"}</h1>
        <p className="auth-subtitle">
          {isSignup
            ? "Start making smarter cloud decisions."
            : "Log in to continue to CloudWise."}
        </p>

        {error && (
          <div className="auth-alert" role="alert">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="auth-form" noValidate>
          {isSignup && (
            <label className={fieldErrors.name ? "has-error" : ""}>
              Full name
              <input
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
              {fieldErrors.name && <span className="auth-field-error">{fieldErrors.name}</span>}
            </label>
          )}

          <label className={fieldErrors.email ? "has-error" : ""}>
            Email address
            <input
              type="email"
              placeholder="you@example.com"
              value={email}
              onChange={(e) => {
                setEmail(e.target.value);
                if (fieldErrors.email) setFieldErrors((prev) => ({ ...prev, email: "" }));
              }}
              autoComplete="email"
              disabled={submitting}
              required
            />
            {fieldErrors.email && <span className="auth-field-error">{fieldErrors.email}</span>}
          </label>

          <label className={fieldErrors.password ? "has-error" : ""}>
            Password
            <div className="password-field">
              <input
                type={showPassword ? "text" : "password"}
                placeholder={isSignup ? "Minimum 8 characters" : "Password"}
                value={password}
                onChange={(e) => {
                  setPassword(e.target.value);
                  if (fieldErrors.password) setFieldErrors((prev) => ({ ...prev, password: "" }));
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
              isSignup && <span className="auth-field-hint">Use at least 8 characters.</span>
            )}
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
                <Sparkles size={14} /> Reviewer / Demo access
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
              Try demo account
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
    </main>
  );
}
