"use client";

import { FormEvent, useState } from "react";
import { saveBusinessDetails, type BusinessDetails } from "@/lib/api";
import { sortHours } from "@/components/site/SiteRenderer";
import { Alert, Button, Field } from "@/components/ui";

function hoursToText(hours?: Record<string, string> | null) {
  return sortHours(hours).map(([k, v]) => `${k}: ${v}`).join("\n");
}

function textToHours(text: string): Record<string, string> {
  const out: Record<string, string> = {};
  for (const line of text.split("\n")) {
    const i = line.indexOf(":");
    if (i < 1) continue;
    const label = line.slice(0, i).trim();
    const value = line.slice(i + 1).trim();
    if (label && value) out[label] = value;
  }
  return out;
}

export default function DetailsPanel({
  businessId,
  details,
  onSaved,
}: {
  businessId: string;
  details: BusinessDetails;
  onSaved: (d: BusinessDetails) => void;
}) {
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ kind: "success" | "error"; text: string } | null>(null);

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    setMessage(null);
    const f = new FormData(e.currentTarget);
    const get = (k: string) => String(f.get(k) ?? "");
    try {
      const saved = await saveBusinessDetails(businessId, {
        name: get("name"),
        description: get("description"),
        phoneNumber: get("phoneNumber"),
        whatsappNumber: get("whatsappNumber"),
        email: get("email"),
        areaServed: get("areaServed"),
        openingHours: textToHours(get("hours")),
      });
      onSaved(saved);
      setMessage({ kind: "success", text: "Saved. Your preview is up to date." });
    } catch (err) {
      setMessage({ kind: "error", text: err instanceof Error ? err.message : "We couldn't save that." });
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} key={details.name + (details.areaServed ?? "")}>
      <h3 style={{ marginTop: 0 }}>My details</h3>
      {message ? <Alert kind={message.kind}>{message.text}</Alert> : null}
      <Field label="Business name" name="name" id="d-name" defaultValue={details.name} required maxLength={120} />
      <label className="field">
        <span className="field-label">What you do</span>
        <textarea className="field-input" name="description" defaultValue={details.description ?? ""} maxLength={2000} />
      </label>
      <Field label="Phone number" name="phoneNumber" id="d-phone" type="tel" defaultValue={details.phoneNumber ?? ""} />
      <Field label="WhatsApp number" name="whatsappNumber" id="d-wa" type="tel"
        defaultValue={details.whatsappNumber ?? ""} help="Customers tap this to chat to you." />
      <Field label="Email address" name="email" id="d-email" type="email" defaultValue={details.email ?? ""} />
      <Field label="Where you work" name="areaServed" id="d-area" defaultValue={details.areaServed ?? ""}
        placeholder="e.g. Soweto, Johannesburg" maxLength={160} />
      <label className="field">
        <span className="field-label">Opening hours</span>
        <textarea className="field-input" name="hours" defaultValue={hoursToText(details.openingHours)}
          placeholder={"Mon-Fri: 08:00-17:00\nSat: 09:00-13:00\nSun: Closed"} />
        <span className="field-help">One line per day, like “Mon-Fri: 08:00-17:00”.</span>
      </label>
      <Button type="submit" disabled={busy}>{busy ? "Saving…" : "Save my details"}</Button>
    </form>
  );
}
