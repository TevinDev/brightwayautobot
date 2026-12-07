"use client";

import { FormEvent, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { ApiError, register, resendVerification } from "@/lib/api";
import { rememberPlanChoice } from "@/lib/plan-choice";
import Link from "next/link";
import { Alert, AuthShell, Button, Field, Select, BUSINESS_CATEGORIES } from "@/components/ui";

type Errors = Partial<Record<"fullName" | "email" | "phone" | "password" | "businessName" | "businessCategory" | "whatsappNumber" | "terms", string>>;

// Order matches the form, so the first problem is the one we move focus to.
const FIELD_ORDER: (keyof Errors)[] = ["fullName", "email", "phone", "password", "businessName", "businessCategory", "whatsappNumber", "terms"];

function validate(v: Record<string, string>, accepted: boolean): Errors {
  const errors: Errors = {};
  if (!v.fullName.trim()) errors.fullName = "Please enter your full name.";
  if (!v.email.trim()) errors.email = "Please enter your email address.";
  else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v.email.trim())) errors.email = "That email address doesn't look right. Check for typos, for example name@example.co.za.";
  if (v.phone.replace(/\D/g, "").length < 9) errors.phone = "Please enter your cellphone number, for example 072 123 4567.";
  if (v.password.length < 10) errors.password = "Your password needs at least 10 characters.";
  if (!v.businessName.trim()) errors.businessName = "Please enter your business name.";
  if (!v.businessCategory) errors.businessCategory = "Please choose your type of business.";
  if (v.whatsappNumber.trim() && v.whatsappNumber.replace(/\D/g, "").length < 9) errors.whatsappNumber = "That WhatsApp number looks too short. Leave it empty to use your cellphone number.";
  if (!accepted) errors.terms = "Please tick this box to continue. It lets us set up your account.";
  return errors;
}

function focusFirst(errors: Errors) {
  const first = FIELD_ORDER.find((k) => errors[k]);
  if (!first) return;
  const el = document.getElementById(first === "terms" ? "acceptTerms" : first);
  el?.focus();
}

export default function RegisterPage() {
  const router = useRouter();
  const [error, setError] = useState<string | null>(null);
  const [errors, setErrors] = useState<Errors>({});
  const [sentTo, setSentTo] = useState<string | null>(null);
  // True when the team has switched email confirmation off: the account can log in straight away.
  const [noConfirm, setNoConfirm] = useState(false);
  const [busy, setBusy] = useState(false);
  const [accepted, setAccepted] = useState(false);
  const [resend, setResend] = useState<{ state: "idle" | "sending" | "sent" | "failed"; message?: string }>({ state: "idle" });

  // A pricing button sends people here as /register?plan=business. Remember it for the "My plan" page.
  useEffect(() => {
    rememberPlanChoice(new URLSearchParams(window.location.search).get("plan"));
  }, []);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    const form = new FormData(e.currentTarget);
    const values = {
      fullName: String(form.get("fullName") || ""),
      email: String(form.get("email") || ""),
      phone: String(form.get("phone") || ""),
      password: String(form.get("password") || ""),
      businessName: String(form.get("businessName") || ""),
      businessCategory: String(form.get("businessCategory") || ""),
      whatsappNumber: String(form.get("whatsappNumber") || ""),
    };

    const found = validate(values, accepted);
    setErrors(found);
    if (Object.keys(found).length > 0) {
      focusFirst(found);
      return;
    }

    setBusy(true);
    try {
      const res = await register({
        ...values,
        email: values.email.trim(),
        whatsappNumber: values.whatsappNumber.trim() || values.phone,
        acceptTerms: accepted,
      });
      setNoConfirm(res.verificationRequired === "false");
      setSentTo(values.email.trim());
    } catch (err: unknown) {
      const fromServer: Errors = {};
      if (err instanceof ApiError && err.fieldErrors) {
        for (const fe of err.fieldErrors) {
          const key = (fe.field === "acceptTerms" ? "terms" : fe.field) as keyof Errors;
          if (FIELD_ORDER.includes(key) && !fromServer[key]) fromServer[key] = fe.message;
        }
      }
      setErrors(fromServer);
      if (Object.keys(fromServer).length > 0) {
        setError("Some details need fixing. We have marked them below.");
        focusFirst(fromServer);
      } else {
        setError(err instanceof Error && err.message ? err.message : "We couldn't create your account. Please try again.");
      }
    } finally {
      setBusy(false);
    }
  }

  async function onResend() {
    if (!sentTo) return;
    setResend({ state: "sending" });
    try {
      const r = await resendVerification(sentTo);
      setResend({ state: "sent", message: r.message });
    } catch (err: unknown) {
      setResend({ state: "failed", message: err instanceof Error && err.message ? err.message : "We couldn't send it again. Please try in a minute." });
    }
  }

  if (sentTo && noConfirm) {
    return (
      <AuthShell title="Your account is ready" subtitle={`You can log in now with ${sentTo} and the password you chose.`}>
        <Button className="btn-block btn-lg" onClick={() => router.push("/login")}>
          Log in
        </Button>
      </AuthShell>
    );
  }

  if (sentTo) {
    return (
      <AuthShell
        title="Check your email"
        subtitle={`We sent a confirmation link to ${sentTo}. Tap it and your account will be ready. It can take a few minutes, and it may land in spam. Your progress is saved, so you can come back any time.`}
      >
        {resend.state === "sent" ? <Alert kind="success">{resend.message}</Alert> : null}
        {resend.state === "failed" ? <Alert kind="error">{resend.message}</Alert> : null}
        <Button className="btn-block btn-lg" onClick={() => router.push("/login")}>
          I&apos;ve confirmed, log me in
        </Button>
        <p className="auth-switch">
          No email yet?{" "}
          <button type="button" className="link-button" onClick={onResend} disabled={resend.state === "sending"}>
            {resend.state === "sending" ? "Sending…" : "Send it again"}
          </button>
          {" · "}
          <button type="button" className="link-button" onClick={() => { setSentTo(null); setResend({ state: "idle" }); }}>
            Wrong address?
          </button>
        </p>
      </AuthShell>
    );
  }

  return (
    <AuthShell title="Create your account" subtitle="One short form, then we'll build your brand and website together.">
        {error ? <Alert kind="error">{error}</Alert> : null}
        <form onSubmit={onSubmit} noValidate>
          <p className="form-section-title">About you</p>
          <Field label="Your full name" name="fullName" id="fullName" required autoComplete="name" placeholder="e.g. Thandi Mokoena" error={errors.fullName} />
          <Field label="Email address" name="email" id="email" type="email" required autoComplete="email" placeholder="you@example.co.za" error={errors.email} />
          <Field
            label="Cellphone number"
            name="phone"
            id="phone"
            type="tel"
            required
            autoComplete="tel"
            help="We use this for account recovery and if we need to help you."
            placeholder="072 123 4567"
            error={errors.phone}
          />
          <Field
            label="Create a password"
            name="password"
            id="password"
            type="password"
            required
            minLength={10}
            autoComplete="new-password"
            help="At least 10 characters."
            error={errors.password}
          />
          <p className="form-section-title">About your business</p>
          <Field label="Business name" name="businessName" id="businessName" required placeholder="e.g. Thandi's Salon" error={errors.businessName} />
          <Select label="What type of business is it?" name="businessCategory" id="businessCategory" required defaultValue="" error={errors.businessCategory}>
            <option value="" disabled>
              Choose your type of business
            </option>
            {BUSINESS_CATEGORIES.map((c) => (
              <option key={c.value} value={c.value}>
                {c.label}
              </option>
            ))}
          </Select>
          <Field
            label="WhatsApp number for customers (optional)"
            name="whatsappNumber"
            id="whatsappNumber"
            type="tel"
            help="We'll put a WhatsApp button on your website so customers can reach you."
            placeholder="Same as my cellphone"
            error={errors.whatsappNumber}
          />
          <label className="check check-terms">
            <input
              id="acceptTerms"
              type="checkbox"
              checked={accepted}
              onChange={(e) => {
                setAccepted(e.target.checked);
                if (e.target.checked) setErrors((prev) => ({ ...prev, terms: undefined }));
              }}
              aria-invalid={errors.terms ? true : undefined}
              aria-describedby={errors.terms ? "acceptTerms-error" : undefined}
            />
            <span>
              I agree to the <Link href="/terms" target="_blank">terms of service</Link> and{" "}
              <Link href="/privacy" target="_blank">privacy policy</Link>.
            </span>
          </label>
          {errors.terms ? <p className="field-error" id="acceptTerms-error" style={{ marginTop: -8 }}>{errors.terms}</p> : null}
          <Button type="submit" className="btn-block btn-lg" disabled={busy}>
            {busy ? "Setting up…" : "Start my website"}
          </Button>
        </form>
        <p className="auth-switch">
          Already have an account? <Link href="/login">Log in</Link>
        </p>
    </AuthShell>
  );
}
