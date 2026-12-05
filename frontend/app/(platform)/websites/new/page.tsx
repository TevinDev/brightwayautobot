"use client";

import { FormEvent, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ApiError, addWebsite, formatRandsShort, getMe, getPlans } from "@/lib/api";
import { pickBusiness, setActiveBusiness } from "@/lib/active-business";
import { Alert, BUSINESS_CATEGORIES, Button, Field, Loading, PageHeader, Select } from "@/components/ui";

type Me = Awaited<ReturnType<typeof getMe>>;

export default function NewWebsitePage() {
  const router = useRouter();
  const [me, setMe] = useState<Me | null>(null);
  const [fromPrice, setFromPrice] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([getMe(), getPlans().catch(() => null)])
      .then(([user, plans]) => {
        setMe(user);
        const prices = plans?.plans.filter((p) => p.available).map((p) => p.priceCents) ?? [];
        setFromPrice(prices.length ? Math.min(...prices) : null);
      })
      .catch((e) => {
        if (e instanceof ApiError && e.status === 401) router.push("/login");
        else setError(e instanceof Error ? e.message : "Something went wrong.");
      });
  }, [router]);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    setBusy(true);
    setError(null);
    try {
      const created = await addWebsite({
        businessName: String(f.get("businessName") ?? ""),
        businessCategory: String(f.get("businessCategory") ?? ""),
        whatsappNumber: String(f.get("whatsappNumber") ?? ""),
      });
      setActiveBusiness(created.id);
      // Start with the logo: it flows into the new website.
      window.location.href = "/brand";
    } catch (err) {
      setError(err instanceof Error ? err.message : "We couldn't add that website.");
      setBusy(false);
    }
  }

  if (error && !me) {
    return (
      <div className="app-page app-page-narrow">
        <Alert kind="error">{error}</Alert>
      </div>
    );
  }
  if (!me) return <Loading label="Loading…" />;

  const current = pickBusiness(me.businesses);
  const allowed = me.addWebsite.allowed;

  return (
    <div className="app-page app-page-narrow">
      <PageHeader
        eyebrow="Your websites"
        title="Add another website"
        subtitle="Run more than one business or brand from the same account. Each website has its own logo, colours, shop, domain and plan."
      />

      {!allowed ? (
        <div className="panel">
          <h2 className="panel-title">Choose a plan first</h2>
          <p className="panel-text">{me.addWebsite.reason}</p>
          <div className="panel-actions">
            <Link href="/billing" className="btn btn-primary">
              Choose a plan{current ? ` for ${current.name}` : ""}
            </Link>
            <Link href="/dashboard" className="btn btn-ghost">Back to dashboard</Link>
          </div>
        </div>
      ) : (
        <>
          <div className="panel price-note">
            <h2 className="panel-title">How it is priced</h2>
            <ul>
              <li>Building and previewing the new website is free.</li>
              <li>
                To put it online, it needs its own plan{fromPrice !== null ? `, from ${formatRandsShort(fromPrice)} a month` : ""}.
                You can pick a different plan for each website.
              </li>
              <li>The free trial is used once per account, so this website doesn&apos;t get another one.</li>
            </ul>
          </div>

          <div className="card">
            {error ? <Alert kind="error">{error}</Alert> : null}
            <form onSubmit={onSubmit}>
              <Field label="Business or website name" name="businessName" id="businessName" required maxLength={120}
                placeholder="e.g. Thandi's Catering" />
              <Select label="What type of business is it?" name="businessCategory" id="businessCategory" required defaultValue="">
                <option value="" disabled>Choose the type of business</option>
                {BUSINESS_CATEGORIES.map((c) => (
                  <option key={c.value} value={c.value}>{c.label}</option>
                ))}
              </Select>
              <Field label="WhatsApp number for customers (optional)" name="whatsappNumber" id="whatsappNumber" type="tel"
                help="We'll put a WhatsApp button on this website." placeholder="072 123 4567" />
              <Button type="submit" className="btn-block btn-lg" disabled={busy}>
                {busy ? "Adding…" : "Add this website"}
              </Button>
            </form>
          </div>
        </>
      )}
    </div>
  );
}
