"use client";

import { Suspense, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import Link from "next/link";
import { verifyEmail } from "@/lib/api";
import { Alert, AuthShell } from "@/components/ui";

function VerifyInner() {
  const params = useSearchParams();
  const [state, setState] = useState<"working" | "ok" | "failed">("working");
  const [message, setMessage] = useState("");

  useEffect(() => {
    const token = params.get("token");
    if (!token) {
      setState("failed");
      setMessage("This link is missing its confirmation code.");
      return;
    }
    verifyEmail(token)
      .then(() => setState("ok"))
      .catch((e: unknown) => {
        setState("failed");
        setMessage(e instanceof Error ? e.message : "This link is no longer valid.");
      });
  }, [params]);

  const title =
    state === "ok" ? "Your email is confirmed" : state === "failed" ? "We couldn't confirm your email" : "Confirming your email…";

  return (
    <AuthShell title={title}>
      {state === "working" && (
        <div className="loading" role="status">
          <span className="spinner" aria-hidden="true" />
          This only takes a moment.
        </div>
      )}
      {state === "ok" && (
        <>
          <p className="auth-subtitle">Your account is ready. Log in and we&apos;ll take you straight to your business.</p>
          <Link href="/login" className="btn btn-primary btn-lg btn-block">
            Log in
          </Link>
        </>
      )}
      {state === "failed" && (
        <>
          <Alert kind="error">{message}</Alert>
          <p className="auth-subtitle">
            If you already confirmed your email, you can simply log in. If the link expired, log in and tap
            &quot;Send me a new link&quot;.
          </p>
          <Link href="/login" className="btn btn-primary btn-lg btn-block">
            Log in
          </Link>
        </>
      )}
    </AuthShell>
  );
}

export default function VerifyEmailPage() {
  return (
    <Suspense>
      <VerifyInner />
    </Suspense>
  );
}
