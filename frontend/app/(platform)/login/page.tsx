"use client";

import { FormEvent, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ApiError, getMe, login } from "@/lib/api";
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

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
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
        setError(err instanceof Error && err.message ? err.message : "We couldn't log you in. Please try again.");
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthShell title="Welcome back" subtitle="Log in to manage your website.">
      {error ? <Alert kind="error">{error}</Alert> : null}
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
