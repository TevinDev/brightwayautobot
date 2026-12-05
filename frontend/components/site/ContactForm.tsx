"use client";
import { useState, type FormEvent } from "react";

/** "Send us a message" form on a live customer website. Goes through the same-origin relay at /api/enquiry. */
export default function ContactForm({ subdomain }: { subdomain: string }) {
  const [state, setState] = useState<"idle" | "sending" | "sent">("idle");
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = new FormData(e.currentTarget);
    setState("sending");
    setError(null);
    try {
      const res = await fetch("/api/enquiry", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          subdomain,
          name: form.get("name"),
          contact: form.get("contact"),
          message: form.get("message"),
          website: form.get("website"),
        }),
      });
      if (!res.ok) {
        let message = "We couldn't send your message. Please try again.";
        try {
          message = (await res.json()).message || message;
        } catch {
          /* keep the default */
        }
        throw new Error(message);
      }
      setState("sent");
    } catch (err) {
      setState("idle");
      setError(err instanceof Error ? err.message : "We couldn't send your message. Please try again.");
    }
  }

  if (state === "sent") {
    return (
      <p className="ws-form-msg" role="status">
        Thank you. Your message has been sent and we will get back to you soon.
      </p>
    );
  }

  return (
    <form className="ws-form" onSubmit={onSubmit}>
      <h4>Send us a message</h4>
      <label>
        Your name
        <input name="name" type="text" required maxLength={120} autoComplete="name" />
      </label>
      <label>
        Your email or phone number
        <input name="contact" type="text" required maxLength={160} autoComplete="email" />
      </label>
      <label>
        Your message
        <textarea name="message" required minLength={3} maxLength={2000} />
      </label>
      {/* Hidden from people. Bots that fill it in are ignored. */}
      <div className="ws-form-hp" aria-hidden="true">
        <label>
          Leave this empty
          <input name="website" type="text" tabIndex={-1} autoComplete="off" />
        </label>
      </div>
      {error ? (
        <p className="ws-form-msg" data-kind="error" role="alert">
          {error}
        </p>
      ) : null}
      <button type="submit" className="ws-btn" disabled={state === "sending"}>
        {state === "sending" ? "Sending…" : "Send message"}
      </button>
    </form>
  );
}
