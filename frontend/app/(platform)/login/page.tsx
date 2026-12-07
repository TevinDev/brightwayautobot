"use client";

import { FormEvent, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ApiError, getMe, login, resendVerification } from "@/lib/api";
import { Alert, AuthShell, Button, Field } from "@/components/ui";

export default function LoginPage() {
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  // Brightway team accounts also enter the 6-digit code from their authenticator app.
  const [needCode, setNeedCode] = useState(false);
  const [code, setCode] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  // Set when the account exists but the email isn't confirmed yet: offers a fresh confirmation link.
  const [unverified, setUnverified] = useState(false);
  const [resend, setResend] = useState<{ state: "idle" | "sending" | "sent" | "failed"; message?: string }>({ state: "idle" });

  async function onResend() {
    setResend({ state: "sending" });
    try {
      const r = await resendVerification(email.trim());
      setResend({ state: "sent", message: r.message });
    } catch (err: unknown) {
      setResend({ state: "failed", message: err instanceof Error && err.message ? err.message : "We couldn't send it. Please try again in a minute." });
    }
  }

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setUnverified(false);
    setResend({ state: "idle" });
    setBusy(true);
    try {
      await login(email, password, needCode ? code.replace(/\s/g, "") : undefined);
      // Team members land on the admin overview, customers on their dashboard.
      let destination = "/dashboard";
      try {
        const me = await getMe();
        if (me.role !== "CUSTOMER") destination = "/admin";
      } catch {
        /* keep the customer default */
      }
      router.push(destination);
    } catch (err: unknown) {
      if (err instanceof ApiError && err.code === "TOTP_REQUIRED") {
        setNeedCode(true);
        setError(null);
      } else {
        if (err instanceof ApiError && err.code === "TOTP_INVALID") setCode("");
        if (err instanceof ApiError && err.code === "EMAIL_NOT_VERIFIED") setUnverified(true);
        setError(err instanceof Error && err.message ? err.message : "We couldn't log you in. Please try again.");
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthShell title="Welcome back" subtitle="Log in to manage your website.">
      {error && !(unverified && resend.state === "sent") ? <Alert kind="error">{error}</Alert> : null}
      {unverified ? (
        resend.state === "sent" ? (
          <Alert kind="success">
            {resend.message} Check your inbox (and spam) for an email from Brightway, tap the link, then log in.
          </Alert>
        ) : (
          <p className="auth-switch">
            Can&apos;t find the email, or the link expired?{" "}
            <button type="button" className="link-button" onClick={onResend} disabled={resend.state === "sending"}>
              {resend.state === "sending" ? "Sending…" : "Send me a new link"}
            </button>
            {resend.state === "failed" ? <span className="field-error"> {resend.message}</span> : null}
          </p>
        )
      ) : null}
      <form onSubmit={onSubmit}>
        <Field label="Email address" name="email" id="email" type="email" required autoComplete="email"
          placeholder="you@example.co.za" value={email} onChange={(e) => setEmail(e.target.value)}
          readOnly={needCode} />
        <Field label="Password" name="password" id="password" type="password" required autoComplete="current-password"
          value={password} onChange={(e) => setPassword(e.target.value)} readOnly={needCode} />
        {needCode ? (
          <Field label="Authenticator code" name="totpCode" id="totpCode" required inputMode="numeric"
            autoComplete="one-time-code" maxLength={8} autoFocus placeholder="123456"
            help="Open your authenticator app and enter the 6-digit code for Brightway."
            value={code} onChange={(e) => setCode(e.target.value)} />
        ) : null}
        <p className="auth-forgot">
          <Link href="/forgot-password">Forgot your password?</Link>
        </p>
        <Button type="submit" className="btn-block btn-lg" disabled={busy}>
          {busy ? "Logging in…" : needCode ? "Verify and log in" : "Log in"}
        </Button>
      </form>
      <p className="auth-switch">
        New to Brightway? <Link href="/register">Create an account</Link>
      </p>
    </AuthShell>
  );
}
