"use client";

import { FormEvent, Suspense, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { resetPassword } from "@/lib/api";
import { Alert, AuthShell, Button, Field } from "@/components/ui";

function ResetInner() {
  const token = useSearchParams().get("token");
  const [done, setDone] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    const form = new FormData(e.currentTarget);
    const password = String(form.get("password") || "");
    if (password.length < 10) {
      setError("Your password must be at least 10 characters.");
      return;
    }
    if (password !== String(form.get("confirm") || "")) {
      setError("The two passwords are not the same. Please type them again.");
      return;
    }
    setBusy(true);
    try {
      await resetPassword(token!, password);
      setDone(true);
    } catch (err: unknown) {
      setError(err instanceof Error && err.message ? err.message : "We couldn't change your password. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  if (!token) {
    return (
      <AuthShell title="This link is not complete" subtitle="Open the link from your email again, or ask for a new one.">
        <Link href="/forgot-password" className="btn btn-primary btn-lg btn-block">
          Send me a new link
        </Link>
      </AuthShell>
    );
  }

  if (done) {
    return (
      <AuthShell title="Your password is updated" subtitle="You can now log in with your new password.">
        <Link href="/login" className="btn btn-primary btn-lg btn-block">
          Log in
        </Link>
      </AuthShell>
    );
  }

  return (
    <AuthShell title="Choose a new password" subtitle="Use at least 10 characters.">
      {error ? <Alert kind="error">{error}</Alert> : null}
      <form onSubmit={onSubmit}>
        <Field label="New password" name="password" id="password" type="password" required minLength={10} autoComplete="new-password" />
        <Field label="Type it again" name="confirm" id="confirm" type="password" required minLength={10} autoComplete="new-password" />
        <Button type="submit" className="btn-block btn-lg" disabled={busy}>
          {busy ? "Saving…" : "Save new password"}
        </Button>
      </form>
      <p className="auth-switch">
        Link not working? <Link href="/forgot-password">Ask for a new one</Link>
      </p>
    </AuthShell>
  );
}

export default function ResetPasswordPage() {
  return (
    <Suspense>
      <ResetInner />
    </Suspense>
  );
}
