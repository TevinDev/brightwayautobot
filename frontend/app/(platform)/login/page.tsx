"use client";

import { FormEvent, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { login } from "@/lib/api";
import { Alert, Button, Field } from "@/components/ui";

export default function LoginPage() {
  const router = useRouter();
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    const form = new FormData(e.currentTarget);
    try {
      await login(String(form.get("email")), String(form.get("password")));
      router.push("/dashboard");
    } catch (err: unknown) {
      setError(err instanceof Error && err.message ? err.message : "We couldn't log you in. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="container-narrow">
      <div className="card">
        <h1 style={{ fontSize: "1.5rem" }}>Welcome back</h1>
        {error ? <Alert kind="error">{error}</Alert> : null}
        <form onSubmit={onSubmit}>
          <Field label="Email address" name="email" id="email" type="email" required autoComplete="email" />
          <Field label="Password" name="password" id="password" type="password" required autoComplete="current-password" />
          <Button type="submit" className="btn-block btn-lg" disabled={busy}>
            {busy ? "Logging in…" : "Log in"}
          </Button>
        </form>
        <p style={{ textAlign: "center" }}>
          <Link href="/register">Create a new account</Link>
        </p>
      </div>
    </div>
  );
}
