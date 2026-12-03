"use client";

import { FormEvent, useState } from "react";
import { useRouter } from "next/navigation";
import { register } from "@/lib/api";
import { Alert, Button, Field, Select, BUSINESS_CATEGORIES } from "@/components/ui";

export default function RegisterPage() {
  const router = useRouter();
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    const form = new FormData(e.currentTarget);
    try {
      await register({
        email: String(form.get("email")),
        phone: String(form.get("phone")),
        fullName: String(form.get("fullName")),
        password: String(form.get("password")),
        businessName: String(form.get("businessName")),
        businessCategory: String(form.get("businessCategory")),
        whatsappNumber: String(form.get("whatsappNumber") || form.get("phone")),
      });
      setDone(true);
    } catch (err: unknown) {
      setError(err instanceof Error && err.message ? err.message : "We couldn't create your account. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  if (done) {
    return (
      <div className="container-narrow">
        <div className="card" style={{ textAlign: "center" }}>
          <h2>Check your email 📬</h2>
          <p>
            We sent you a confirmation link. Tap it and your account will be ready.
            Your progress is saved — you can come back any time.
          </p>
          <Button onClick={() => router.push("/login")}>I&apos;ve confirmed — log in</Button>
        </div>
      </div>
    );
  }

  return (
    <div className="container-narrow">
      <div className="card">
        <h1 style={{ fontSize: "1.5rem" }}>Create my business website</h1>
        <p style={{ color: "var(--ink-soft)" }}>One short form, then we&apos;ll build your brand together.</p>
        {error ? <Alert kind="error">{error}</Alert> : null}
        <form onSubmit={onSubmit} noValidate>
          <Field label="Your full name" name="fullName" id="fullName" required autoComplete="name" placeholder="e.g. Thandi Mokoena" />
          <Field label="Email address" name="email" id="email" type="email" required autoComplete="email" placeholder="you@example.co.za" />
          <Field
            label="Cellphone number"
            name="phone"
            id="phone"
            type="tel"
            required
            help="We use this for account recovery and WhatsApp support."
            placeholder="072 123 4567"
          />
          <Field
            label="Create a password"
            name="password"
            id="password"
            type="password"
            required
            minLength={10}
            autoComplete="new-password"
            help="At least 10 characters."
          />
          <Field label="Business name" name="businessName" id="businessName" required placeholder="e.g. Thandi's Salon" />
          <Select label="What type of business is it?" name="businessCategory" id="businessCategory" required defaultValue="">
            <option value="" disabled>
              Choose your type of business
            </option>
            {BUSINESS_CATEGORIES.map((c) => (
              <option key={c.value} value={c.value}>
                {c.label}
              </option>
            ))}
          </Select>
          <Field
            label="WhatsApp number for customers (optional)"
            name="whatsappNumber"
            id="whatsappNumber"
            type="tel"
            help="We'll put a WhatsApp button on your website so customers can reach you."
            placeholder="Same as my cellphone"
          />
          <Button type="submit" className="btn-block btn-lg" disabled={busy}>
            {busy ? "Setting up…" : "Start my website"}
          </Button>
        </form>
        <p style={{ textAlign: "center" }}>
          Already have an account? <a href="/login">Log in</a>
        </p>
      </div>
    </div>
  );
}
