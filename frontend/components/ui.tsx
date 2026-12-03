"use client";

import { ReactNode, ButtonHTMLAttributes, InputHTMLAttributes } from "react";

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
  ...props
}: InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  help?: string;
  hint?: string;
}) {
  return (
    <label className="field">
      <span className="field-label">{label}</span>
      <input className="field-input" aria-describedby={help ? `${props.id}-help` : undefined} {...props} />
      {help ? <span className="field-help" id={`${props.id}-help`}>{help}</span> : null}
      {hint ? <span className="field-hint">{hint}</span> : null}
    </label>
  );
}

export function Select({
  label,
  children,
  ...props
}: React.SelectHTMLAttributes<HTMLSelectElement> & { label: string }) {
  return (
    <label className="field">
      <span className="field-label">{label}</span>
      <select className="field-input" {...props}>
        {children}
      </select>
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
        <li key={label} className={`step ${i < current ? "done" : ""} ${i === current ? "current" : ""}`}>
          <span className="step-dot" aria-hidden="true">{i < current ? "✓" : i + 1}</span>
          <span className="step-label">{label}</span>
        </li>
      ))}
    </ol>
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
