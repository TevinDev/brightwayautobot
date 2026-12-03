"use client";

import { Suspense, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import Link from "next/link";
import { verifyEmail } from "@/lib/api";
import { Alert } from "@/components/ui";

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

  return (
    <div className="container-narrow">
      <div className="card" style={{ textAlign: "center" }}>
        <h1 style={{ fontSize: "1.4rem" }}>
          {state === "ok" ? "Your email is confirmed 🎉" : state === "failed" ? "Hmm, that didn't work" : "Confirming…"}
        </h1>
        {state === "ok" && (
          <>
            <p>Your account is ready. Log in and we&apos;ll take you straight to your business.</p>
            <Link href="/login" className="btn btn-primary btn-lg" style={{ textDecoration: "none" }}>
              Log in
            </Link>
          </>
        )}
        {state === "failed" && (
          <>
            <Alert kind="error">{message}</Alert>
            <p>
              The link may have expired. <Link href="/login">Log in</Link> and we can send you a new one.
            </p>
          </>
        )}
      </div>
    </div>
  );
}

export default function VerifyEmailPage() {
  return (
    <Suspense>
      <VerifyInner />
    </Suspense>
  );
}
