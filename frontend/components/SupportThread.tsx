"use client";
import { useState, type FormEvent } from "react";
import type { SupportRequest, SupportStatus } from "@/lib/api";
import { Alert, Button, StatusBadge } from "@/components/ui";

export const STATUS_LABEL: Record<SupportStatus, string> = {
  OPEN: "Waiting for Brightway",
  IN_PROGRESS: "Brightway replied",
  RESOLVED: "Resolved",
};

export function statusTone(s: SupportStatus): "ok" | "warn" | "neutral" {
  return s === "RESOLVED" ? "ok" : s === "OPEN" ? "warn" : "neutral";
}

export const when = (iso: string) =>
  new Date(iso).toLocaleString("en-ZA", { dateStyle: "medium", timeStyle: "short" });

/** One support conversation with a reply box. Used by customers and by staff ("me" decides which side is which). */
export function SupportThread({
  request,
  me,
  onReply,
  actions,
}: {
  request: SupportRequest;
  me: "customer" | "staff";
  onReply: (message: string) => Promise<void>;
  actions?: React.ReactNode;
}) {
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!text.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await onReply(text);
      setText("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not send your message.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="ticket">
      <div className="ticket-head">
        <div>
          <h2 className="panel-title">{request.subject}</h2>
          <span className="panel-meta">
            Opened {when(request.createdAt)}
            {me === "staff" && request.businessName ? ` · ${request.businessName}` : ""}
            {me === "staff" && request.customerEmail ? ` · ${request.customerEmail}` : ""}
          </span>
        </div>
        <StatusBadge tone={statusTone(request.status)}>{STATUS_LABEL[request.status]}</StatusBadge>
      </div>
      <ol className="ticket-messages">
        {(request.messages ?? []).map((m) => {
          const mine = me === "staff" ? m.fromStaff : !m.fromStaff;
          return (
            <li key={m.id} className={mine ? "ticket-msg ticket-msg-mine" : "ticket-msg"}>
              <span className="ticket-msg-who">
                {m.ai ? "Brightway assistant (AI)" : m.fromStaff ? "Brightway team" : me === "staff" ? "Customer" : "You"} · {when(m.createdAt)}
              </span>
              <p>{m.body}</p>
            </li>
          );
        })}
      </ol>
      {error ? <Alert kind="error">{error}</Alert> : null}
      <form onSubmit={submit} className="ticket-reply">
        <label className="field">
          <span className="field-label">{me === "staff" ? "Reply to the customer" : "Add a message"}</span>
          <textarea
            className="field-input"
            value={text}
            maxLength={4000}
            onChange={(e) => setText(e.target.value)}
            placeholder={request.status === "RESOLVED" && me === "customer" ? "Writing again reopens this request." : ""}
          />
        </label>
        <div className="panel-actions">
          <Button type="submit" disabled={busy || !text.trim()}>{busy ? "Sending…" : "Send"}</Button>
          {actions}
        </div>
      </form>
    </div>
  );
}
