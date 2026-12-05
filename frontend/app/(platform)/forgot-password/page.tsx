"use client";

import { FormEvent, useState } from "react";
import Link from "next/link";
import { forgotPassword } from "@/lib/api";
import { Alert, AuthShell, Button, Field } from "@/components/ui";

export default function ForgotPasswordPage() {
  const [sentTo, setSentTo] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    const email = String(new FormData(e.currentTarget).get("email") || "").trim();
    try {
      await forgotPassword(email);
      setSentTo(email);
    } catch (err: unknown) {
      setError(err instanceof Error && err.message ? err.message : "We couldn't send the email. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  if (sentTo) {
    return (
      <AuthShell
        title="Check your email"
        subtitle={`If ${sentTo} has an account, we have sent a link to choose a new password. It can take a few minutes. Check your spam folder too.`}
      >
        <Link href="/login" className="btn btn-primary btn-lg btn-block">
          Back to log in
        </Link>
        <p className="auth-switch">
          Wrong address? <button type="button" className="link-button" onClick={() => setSentTo(null)}>Try again</button>
        </p>
      </AuthShell>
    );
  }

  return (
    <AuthShell title="Forgot your password?" subtitle="Enter your email address and we will send you a link to choose a new one.">
      {error ? <Alert kind="error">{error}</Alert> : null}
      <form onSubmit={onSubmit}>
        <Field label="Email address" name="email" id="email" type="email" required autoComplete="email" placeholder="you@example.co.za" />
        <Button type="submit" className="btn-block btn-lg" disabled={busy}>
          {busy ? "Sending…" : "Send me the link"}
        </Button>
      </form>
      <p className="auth-switch">
        Remembered it? <Link href="/login">Log in</Link>
      </p>
    </AuthShell>
  );
}
