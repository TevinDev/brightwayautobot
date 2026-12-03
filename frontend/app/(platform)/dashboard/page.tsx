"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { getMe, logout } from "@/lib/api";
import { Button, Card } from "@/components/ui";

const STEP_LABELS: Record<string, string> = {
  BUSINESS_DETAILS: "Tell us about your business",
  LOGO: "Create your logo",
  TEMPLATE: "Choose your website look",
  EDIT: "Make it yours",
  ADDRESS: "Pick your website address",
  PLAN: "Choose your plan",
  DONE: "All set",
};

export default function DashboardPage() {
  const router = useRouter();
  const [me, setMe] = useState<Awaited<ReturnType<typeof getMe>> | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    getMe()
      .then(setMe)
      .catch((e: unknown) => {
        if (e instanceof Object && "status" in e && (e as { status: number }).status === 401) {
          router.push("/login");
        } else {
          setError(e instanceof Error ? e.message : "Something went wrong.");
        }
      });
  }, [router]);

  if (error) return <div className="container-narrow"><Card>{error}</Card></div>;
  if (!me) return <div className="container-narrow"><Card>Loading…</Card></div>;

  const business = me.businesses[0];

  return (
    <div className="container">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
        <h1 style={{ fontSize: "1.5rem" }}>Hi {me.fullName.split(" ")[0]} 👋</h1>
        <Button variant="ghost" onClick={() => logout()}>
          Log out
        </Button>
      </div>

      <div className="card">
        <h2>{business ? business.name : "Your business"}</h2>
        {me.onboarding.completed ? (
          <p>Your website is set up. More tools are coming in the next phase.</p>
        ) : (
          <>
            <p>
              Next step: <strong>{STEP_LABELS[me.onboarding.currentStep] || me.onboarding.currentStep}</strong>
            </p>
            <Button className="btn-lg" onClick={() => router.push("/onboarding")}>
              Continue setup
            </Button>
          </>
        )}
      </div>

      <div className="card">
        <h3>My website</h3>
        <p>Change your words, pictures and details, then publish.</p>
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <Button onClick={() => router.push("/website")}>Edit my website</Button>
          <Button variant="secondary" onClick={() => router.push("/brand")}>My logo and colours</Button>
        </div>
      </div>

      <div className="card">
        <h3>Need help?</h3>
        <p>Our team is on WhatsApp whenever you get stuck — no question is too small.</p>
        <a className="btn btn-secondary" href="https://wa.me/27000000000" style={{ textDecoration: "none" }}>
          Chat to us on WhatsApp
        </a>
      </div>
    </div>
  );
}
