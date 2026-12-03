"use client";

import { useEffect } from "react";

/** Counts one page view. No cookies and no visitor identifiers; skipped when Do Not Track is on. */
export default function VisitBeacon({ subdomain }: { subdomain: string }) {
  useEffect(() => {
    if (navigator.doNotTrack === "1") return;
    const body = JSON.stringify({ subdomain, path: "/" });
    const sent = navigator.sendBeacon?.("/api/visit", new Blob([body], { type: "application/json" }));
    if (!sent) {
      fetch("/api/visit", { method: "POST", body, keepalive: true, headers: { "Content-Type": "application/json" } }).catch(
        () => {},
      );
    }
  }, [subdomain]);
  return null;
}
