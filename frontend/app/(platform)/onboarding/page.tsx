"use client";

import { FormEvent, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { api, getBusinessDetails, getMe, type BusinessDetails } from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { Alert, Button, Card, Field, PageHeader, Stepper } from "@/components/ui";

const STEPS = [
  { key: "BUSINESS_DETAILS", label: "Your business" },
  { key: "LOGO", label: "Your logo" },
  { key: "TEMPLATE", label: "Your look" },
  { key: "EDIT", label: "Make it yours" },
  { key: "ADDRESS", label: "Your domain" },
  { key: "PLAN", label: "Your plan" },
];

function stepIndex(current: string) {
  const i = STEPS.findIndex((s) => s.key === current);
  return i === -1 ? 0 : i;
}

export default function OnboardingPage() {
  const router = useRouter();
  const [current, setCurrent] = useState("BUSINESS_DETAILS");
  const [saved, setSaved] = useState<Record<string, Record<string, string>>>({});
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [status, setStatus] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  // What the business already has (from sign-up). Prefills the form so saving never wipes it.
  const [details, setDetails] = useState<BusinessDetails | null>(null);

  useEffect(() => {
    getMe().then((me) => {
      setCurrent(me.onboarding.currentStep);
      const id = pickBusiness(me.businesses)?.id ?? null;
      setBusinessId(id);
      if (id) getBusinessDetails(id).then(setDetails).catch(() => {});
    }).catch(() => router.push("/login"));
    api<{ savedSteps: Record<string, Record<string, string>> }>("/api/v1/onboarding/state")
      .then((s) => setSaved(s.savedSteps || {}))
      .catch(() => {});
  }, [router]);

  async function saveBusinessDetails(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    const form = new FormData(e.currentTarget);
    const whatsapp = String(form.get("whatsappNumber") || "").trim();
    const payload = {
      description: String(form.get("description") || ""),
      areaServed: String(form.get("areaServed") || ""),
      // Left empty means "keep the number I gave at sign-up". A blank value would remove the WhatsApp button.
      whatsappNumber: whatsapp || undefined,
    };
    try {
      if (businessId) {
        await api(`/api/v1/businesses/${businessId}`, {
          method: "PUT",
          body: JSON.stringify(payload),
        });
      }
      const result = await api<{ currentStep: string }>(
        "/api/v1/onboarding/step/business_details",
        { method: "PUT", body: JSON.stringify(payload) },
      );
      setCurrent(result.currentStep);
      setStatus("Saved. We'll keep everything safe while you're away.");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Something went wrong.");
    }
  }

  const step = stepIndex(current);

  return (
    <div className="app-page app-page-narrow">
      <PageHeader
        eyebrow={`Step ${Math.min(step + 1, STEPS.length)} of ${STEPS.length}`}
        title="Set up your business"
        subtitle="Everything saves as you go, so you can stop and come back any time."
      />
      <Stepper current={step} steps={STEPS.map((s) => s.label)} />
      {status ? <Alert kind="success">{status}</Alert> : null}
      {error ? <Alert kind="error">{error}</Alert> : null}

      {current === "BUSINESS_DETAILS" && (
        <Card>
          <h2>Tell us about your business</h2>
          <p style={{ color: "var(--ink-soft)" }}>
            The more we know, the better we can fill in your website for you. You can always change this later.
          </p>
          {/* key: re-create the fields once saved details arrive, so their default values show */}
          <form onSubmit={saveBusinessDetails} key={details ? "loaded" : "loading"}>
            <Field
              label="Describe what you do"
              name="description"
              id="description"
              defaultValue={saved["business_details"]?.description || details?.description || ""}
              placeholder="e.g. Family salon — braids, cuts and treatments in Soweto"
            />
            <Field
              label="Where do you work? (area)"
              name="areaServed"
              id="areaServed"
              defaultValue={saved["business_details"]?.areaServed || details?.areaServed || ""}
              placeholder="e.g. Soweto, Johannesburg"
              help="Customers will see this on your website."
            />
            <Field
              label="WhatsApp number for customers"
              name="whatsappNumber"
              id="whatsappNumber"
              type="tel"
              defaultValue={details?.whatsappNumber || saved["business_details"]?.whatsappNumber || ""}
              placeholder="072 123 4567"
              help="We put a WhatsApp button on your website so customers can message you."
            />
            <Button type="submit" className="btn-lg btn-block">
              Save and continue
            </Button>
          </form>
        </Card>
      )}

      {current === "LOGO" && (
        <Card>
          <h2>Your logo</h2>
          <p style={{ color: "var(--ink-soft)" }}>
            A professional logo builds trust instantly. Choose one of the options below.
          </p>
          <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
            <Button className="btn-lg" onClick={() => router.push("/brand?logo=create")}>
              Create my logo
            </Button>
            <Button variant="secondary" className="btn-lg" onClick={() => router.push("/brand?logo=upload")}>
              I already have one
            </Button>
          </div>
        </Card>
      )}

      {(current === "TEMPLATE" || current === "EDIT" || current === "ADDRESS") && (
        <Card>
          <h2>Build your website</h2>
          <p>
            Pick a look, change the words and pictures, choose your domain and publish.
            Everything saves by itself.
          </p>
          <Button className="btn-lg" onClick={() => router.push("/website")}>
            Open my website
          </Button>
        </Card>
      )}

      {current === "PLAN" && (
        <Card>
          <h2>Choose your plan</h2>
          <p>Try any plan free for 7 days. No card needed. Your website is saved and ready.</p>
          <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
            <Button className="btn-lg" onClick={() => router.push("/billing")}>See plans and start my free trial</Button>
            <Button variant="secondary" className="btn-lg" onClick={() => router.push("/dashboard")}>
              Back to my dashboard
            </Button>
          </div>
        </Card>
      )}

      {current === "DONE" && (
        <Card>
          <h2>You&apos;re all set</h2>
          <p style={{ color: "var(--ink-soft)" }}>Your business is set up. Manage everything from your dashboard.</p>
          <Button onClick={() => router.push("/dashboard")}>Go to my dashboard</Button>
        </Card>
      )}
    </div>
  );
}
