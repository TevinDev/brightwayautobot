"use client";
import { Suspense, useEffect, useRef, useState } from "react";
import { useSearchParams } from "next/navigation";
import Link from "next/link";
import { confirmEmailChange } from "@/lib/api";
import { Alert, AuthShell } from "@/components/ui";

function ConfirmInner() {
  const params = useSearchParams();
  const [state, setState] = useState<"working" | "ok" | "failed">("working");
  const [message, setMessage] = useState("");
  const sent = useRef(false); // the link works once, so never send it twice (React strict mode runs effects twice)

  useEffect(() => {
    if (sent.current) return;
    sent.current = true;
    const token = params.get("token");
    if (!token) {
      setState("failed");
      setMessage("This link is missing its confirmation code.");
      return;
    }
    confirmEmailChange(token)
      .then((r) => {
        setMessage(r.message);
        setState("ok");
      })
      .catch((e: unknown) => {
        setState("failed");
        setMessage(e instanceof Error ? e.message : "This link is no longer valid.");
      });
  }, [params]);

  const title =
    state === "ok" ? "Your new email is confirmed" : state === "failed" ? "We couldn't change your email" : "Confirming your new email…";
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
          <p className="auth-subtitle">{message}</p>
          <Link href="/account" className="btn btn-primary btn-lg btn-block">Go to my account</Link>
        </>
      )}
      {state === "failed" && (
        <>
          <Alert kind="error">{message}</Alert>
          <p className="auth-subtitle">
            The link may have expired or been replaced by a newer one. Ask for a new link on <Link href="/account">My account</Link>.
          </p>
        </>
      )}
    </AuthShell>
  );
}

export default function ConfirmEmailPage() {
  return (
    <Suspense>
      <ConfirmInner />
    </Suspense>
  );
}
