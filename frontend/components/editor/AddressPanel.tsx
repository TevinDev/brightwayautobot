"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { checkAddress, setAddress } from "@/lib/api";
import { Alert, Button } from "@/components/ui";

export default function AddressPanel({
  businessId,
  current,
  onSaved,
}: {
  businessId: string;
  current: string;
  onSaved: (subdomain: string) => void;
}) {
  const [value, setValue] = useState(current);
  const [result, setResult] = useState<{ available: boolean; reason?: string | null; suggestion?: string | null } | null>(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ kind: "success" | "error"; text: string } | null>(null);

  useEffect(() => {
    if (value === current) {
      setResult(null);
      return;
    }
    const t = setTimeout(() => {
      checkAddress(businessId, value).then(setResult).catch(() => setResult(null));
    }, 500);
    return () => clearTimeout(t);
  }, [value, current, businessId]);

  async function save() {
    setBusy(true);
    setMessage(null);
    try {
      const site = await setAddress(businessId, value);
      onSaved(site.subdomain);
      setMessage({ kind: "success", text: "Your website address is saved." });
    } catch (e) {
      setMessage({ kind: "error", text: e instanceof Error ? e.message : "We couldn't save that address." });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <h3 style={{ marginTop: 0 }}>My website address</h3>
      <p style={{ color: "var(--ink-soft)" }}>This is what customers type to find you.</p>
      {message ? <Alert kind={message.kind}>{message.text}</Alert> : null}
      <label className="field">
        <span className="field-label">Choose your address</span>
        <div style={{ display: "flex", alignItems: "center", gap: 6, flexWrap: "wrap" }}>
          <input className="field-input" style={{ flex: 1, minWidth: 140 }} value={value} maxLength={31}
            onChange={(e) => setValue(e.target.value.toLowerCase())} aria-label="Website address" />
          <span>.brightwaydigital.co.za</span>
        </div>
      </label>
      {result && !result.available ? (
        <Alert kind="error">
          {result.reason}{" "}
          {result.suggestion ? (
            <button type="button" className="btn btn-ghost" onClick={() => setValue(result.suggestion ?? value)}>
              Use “{result.suggestion}”
            </button>
          ) : null}
        </Alert>
      ) : null}
      {result?.available ? <Alert kind="success">Good news, that address is free.</Alert> : null}
      <Button type="button" onClick={save} disabled={busy || value === current || (result !== null && !result.available)}>
        {busy ? "Saving…" : "Save this address"}
      </Button>
      <p style={{ marginTop: 20 }}>
        Want your own address, like <strong>mybusiness.co.za</strong>? <Link href="/domain">Connect or get one here</Link>.
      </p>
    </div>
  );
}
