"use client";

import { ReactNode, ButtonHTMLAttributes, InputHTMLAttributes, useState } from "react";

export function Card({ children }: { children: ReactNode }) {
  return <div className="card">{children}</div>;
}

export function Button({
  variant = "primary",
  size = "md",
  className = "",
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: "primary" | "secondary" | "ghost"; size?: "md" | "lg" }) {
  return (
    <button
      className={`btn btn-${variant} btn-${size} ${className}`}
      {...props}
    />
  );
}

export function Field({
  label,
  help,
  hint,
  error,
  ...props
}: InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  help?: string;
  hint?: string;
  /** Message shown under the field when its value is not acceptable. */
  error?: string;
}) {
  const [shown, setShown] = useState(false);
  const isPassword = props.type === "password";
  const describedBy = [help ? `${props.id}-help` : null, error ? `${props.id}-error` : null].filter(Boolean).join(" ");
  const input = (
    <input
      className="field-input"
      aria-describedby={describedBy || undefined}
      aria-invalid={error ? true : undefined}
      {...props}
      type={isPassword && shown ? "text" : props.type}
    />
  );
  return (
    <label className="field">
      <span className="field-label">{label}</span>
      {isPassword ? (
        <span className="field-wrap">
          {input}
          <button
            type="button"
            className="field-toggle"
            onClick={() => setShown((v) => !v)}
            aria-label="Show password"
            aria-pressed={shown}
          >
            {shown ? "Hide" : "Show"}
          </button>
        </span>
      ) : (
        input
      )}
      {help ? <span className="field-help" id={`${props.id}-help`}>{help}</span> : null}
      {hint ? <span className="field-hint">{hint}</span> : null}
      {error ? <span className="field-error" id={`${props.id}-error`}>{error}</span> : null}
    </label>
  );
}
export function Select({
  label,
  error,
  children,
  ...props
}: React.SelectHTMLAttributes<HTMLSelectElement> & { label: string; error?: string }) {
  return (
    <label className="field">
      <span className="field-label">{label}</span>
      <select
        className="field-input"
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${props.id}-error` : undefined}
        {...props}
      >
        {children}
      </select>
      {error ? <span className="field-error" id={`${props.id}-error`}>{error}</span> : null}
    </label>
  );
}

export function Alert({ kind, children }: { kind: "error" | "success" | "info"; children: ReactNode }) {
  return <div className={`alert alert-${kind}`} role={kind === "error" ? "alert" : "status"}>{children}</div>;
}

export function Stepper({ current, steps }: { current: number; steps: string[] }) {
  return (
    <ol className="stepper" aria-label="Your progress">
      {steps.map((label, i) => (
        <li key={label} className={`step ${i < current ? "done" : ""} ${i === current ? "current" : ""}`} aria-current={i === current ? "step" : undefined}>
          <span className="step-dot" aria-hidden="true">{i < current ? "✓" : i + 1}</span>
          <span className="step-label">{label}</span>
        </li>
      ))}
    </ol>
  );
}

/** Title row used at the top of every signed-in page. */
export function PageHeader({
  eyebrow,
  title,
  subtitle,
  actions,
}: {
  eyebrow?: string;
  title: ReactNode;
  subtitle?: ReactNode;
  actions?: ReactNode;
}) {
  return (
    <div className="page-header">
      <div>
        {eyebrow ? <span className="page-eyebrow">{eyebrow}</span> : null}
        <h1 className="page-title">{title}</h1>
        {subtitle ? <p className="page-subtitle">{subtitle}</p> : null}
      </div>
      {actions ? <div className="page-actions">{actions}</div> : null}
    </div>
  );
}

/** Pill with a coloured dot: green for good, grey for neutral, amber for waiting, red for problems. */
export function StatusBadge({ tone = "neutral", children }: { tone?: "ok" | "neutral" | "warn" | "error"; children: ReactNode }) {
  return <span className={`status status-${tone}`}>{children}</span>;
}

export function Loading({ label = "Loading…" }: { label?: string }) {
  return (
    <div className="app-page">
      <div className="loading" role="status">
        <span className="spinner" aria-hidden="true" />
        {label}
      </div>
    </div>
  );
}

const AUTH_POINTS: { icon: ReactNode; title: string; text: string }[] = [
  {
    title: "Logo, colours and website, done for you",
    text: "Answer a few questions and we build it together.",
    icon: (
      <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M12 3l1.9 4.6L18.5 9l-4.6 1.9L12 15.5l-1.9-4.6L5.5 9l4.6-1.4z" /><path d="M19 15l.8 2 2 .8-2 .8L19 20.6l-.8-2-2-.8 2-.8z" /></svg>
    ),
  },
  {
    title: "Edit by tapping on words and pictures",
    text: "No design or technical skills needed.",
    icon: (
      <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M9 11V5a2 2 0 014 0v6" /><path d="M13 11.5a2 2 0 014 0V14a6 6 0 01-6 6h-1a6 6 0 01-5-2.7L3 14a1.8 1.8 0 013-2l3 2.5" /></svg>
    ),
  },
  {
    title: "Help on WhatsApp whenever you need it",
    text: "Real people, in plain language.",
    icon: (
      <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M21 12a8.5 8.5 0 01-12.6 7.4L3 21l1.7-5.2A8.5 8.5 0 1121 12z" /></svg>
    ),
  },
];

/** Two-panel layout for log in, sign up and email confirmation. */
export function AuthShell({ title, subtitle, children }: { title: string; subtitle?: ReactNode; children: ReactNode }) {
  return (
    <div className="auth-page">
      <div className="auth-shell">
        <aside className="auth-aside" aria-hidden="true">
          <span className="auth-pill">From R99 per month, VAT included</span>
          <h2>
            A professional website for your business, <em>made simple.</em>
          </h2>
          <ul>
            {AUTH_POINTS.map((p) => (
              <li key={p.title}>
                <span className="auth-icon">{p.icon}</span>
                <span>
                  <strong>{p.title}</strong>
                  <small>{p.text}</small>
                </span>
              </li>
            ))}
          </ul>
          <div className="auth-preview">
            <div className="auth-preview-bar">
              <i /><i /><i />
              <span>yourbusiness.brightwaydigital.co.za</span>
            </div>
            <div className="auth-preview-body">
              <span className="auth-preview-logo" />
              <span className="auth-preview-line w70" />
              <span className="auth-preview-line w50" />
              <span className="auth-preview-cta" />
            </div>
            <div className="auth-preview-live"><b /> Your site is live</div>
          </div>
        </aside>
        <section className="auth-panel">
          <h1 className="auth-title">{title}</h1>
          {subtitle ? <p className="auth-subtitle">{subtitle}</p> : null}
          {children}
        </section>
      </div>
    </div>
  );
}
export const BUSINESS_CATEGORIES: { value: string; label: string }[] = [
  { value: "SALON", label: "Salon" },
  { value: "BEAUTY", label: "Beauty" },
  { value: "PLUMBING", label: "Plumbing" },
  { value: "ELECTRICAL", label: "Electrical" },
  { value: "CONSTRUCTION", label: "Construction / Contractor" },
  { value: "RESTAURANT", label: "Restaurant" },
  { value: "FOOD", label: "Food business" },
  { value: "CLOTHING", label: "Clothing brand" },
  { value: "RETAIL", label: "Retail shop" },
  { value: "CONSULTING", label: "Consulting" },
  { value: "PROFESSIONAL", label: "Professional services" },
  { value: "STARTUP", label: "Startup" },
  { value: "FREELANCER", label: "Freelancer" },
  { value: "OTHER", label: "Something else" },
];
