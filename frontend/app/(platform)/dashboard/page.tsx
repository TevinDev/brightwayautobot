"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ApiError,
  getAnalytics,
  getMe,
  getWebsite,
  listDomains,
  logout,
  type Analytics,
  type DomainView,
  type SiteView,
} from "@/lib/api";
import { Alert, Button, Card } from "@/components/ui";

const STEP_LABELS: Record<string, string> = {
  BUSINESS_DETAILS: "Tell us about your business",
  LOGO: "Create your logo",
  TEMPLATE: "Choose your website look",
  EDIT: "Make it yours",
  ADDRESS: "Pick your website address",
  PLAN: "Choose your plan",
  DONE: "All set",
};

type Me = Awaited<ReturnType<typeof getMe>>;

export default function DashboardPage() {
  const router = useRouter();
  const [me, setMe] = useState<Me | null>(null);
  const [site, setSite] = useState<SiteView | null>(null);
  const [domains, setDomains] = useState<DomainView[]>([]);
  const [stats, setStats] = useState<Analytics | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    (async () => {
      const user = await getMe();
      setMe(user);
      const biz = user.businesses[0];
      if (!biz) return;
      const [website, doms, analytics] = await Promise.all([
        getWebsite(biz.id),
        listDomains(biz.id).then((r) => r.items),
        getAnalytics(biz.id, 30),
      ]);
      setSite(website);
      setDomains(doms);
      setStats(analytics);
    })().catch((e: unknown) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(e instanceof Error ? e.message : "Something went wrong.");
    });
  }, [router]);

  if (error) return <div className="container-narrow"><Card>{error}</Card></div>;
  if (!me) return <div className="container-narrow"><Card>Loading…</Card></div>;

  const business = me.businesses[0];
  const activeDomain = domains.find((d) => d.status === "ACTIVE");
  const address = activeDomain ? activeDomain.domain : site ? `${site.subdomain}.brightwaydigital.co.za` : null;
  const live = site?.status === "PUBLISHED";

  return (
    <div className="container">
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
        <h1 style={{ fontSize: "1.5rem" }}>Hi {me.fullName.split(" ")[0]} 👋</h1>
        <Button variant="ghost" onClick={() => logout()}>Log out</Button>
      </div>

      {!me.onboarding.completed && !site ? (
        <Card>
          <h2>{business?.name ?? "Your business"}</h2>
          <p>Next step: <strong>{STEP_LABELS[me.onboarding.currentStep] ?? me.onboarding.currentStep}</strong></p>
          <Button className="btn-lg" onClick={() => router.push("/onboarding")}>Continue setup</Button>
        </Card>
      ) : null}

      <div className="card">
        <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
          <h2 style={{ margin: 0 }}>My website</h2>
          {site ? (
            <span className={`save-pill ${site.suspended ? "error" : ""}`}>
              {site.suspended ? "Paused" : live ? "Live" : "Not published yet"}
            </span>
          ) : null}
        </div>
        {site?.suspended ? (
          <Alert kind="error">Your website is paused. Please <a href="https://wa.me/27000000000">message us on WhatsApp</a> and we will help.</Alert>
        ) : null}
        {site ? (
          <>
            <p>
              Address: <strong>{address}</strong>
              {activeDomain ? "" : " (free Brightway address)"}
            </p>
            {live ? <p><Link href={`/site/${site.subdomain}`} target="_blank">View my website</Link></p> : null}
            {site.hasUnpublishedChanges && live ? <p className="field-help">You have changes that are not published yet.</p> : null}
          </>
        ) : (
          <p>You haven&apos;t built your website yet. It only takes a few minutes.</p>
        )}
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <Button onClick={() => router.push("/website")}>{site ? "Edit my website" : "Build my website"}</Button>
          <Button variant="secondary" onClick={() => router.push("/domain")}>My own address</Button>
          <Button variant="secondary" onClick={() => router.push("/brand")}>My logo and colours</Button>
        </div>
      </div>

      {domains.length > 0 ? (
        <div className="card">
          <h3>My own address</h3>
          {domains.map((d) => (
            <p key={d.id} style={{ margin: "4px 0" }}>
              <strong>{d.domain}</strong> <span className={`save-pill ${d.status === "FAILED" ? "error" : ""}`}>{d.statusLabel}</span>
            </p>
          ))}
        </div>
      ) : null}

      <div className="card">
        <h3>Visitors</h3>
        {stats?.hasData ? (
          <>
            <p style={{ fontSize: "1.6rem", margin: "0 0 4px" }}><strong>{stats.totalViews}</strong> page views in the last {stats.days} days</p>
            <ul style={{ margin: 0, paddingLeft: 18 }}>
              {stats.topPages.map((p) => (
                <li key={p.path}>{p.path === "/" ? "Home page" : p.path}: {p.views}</li>
              ))}
            </ul>
          </>
        ) : (
          <p>
            No visitors yet. {live ? "Share your website link to get your first visitors." : "Publish your website to start counting visitors."}
          </p>
        )}
      </div>

      <div className="card">
        <h3>Need help?</h3>
        <p>Our team is on WhatsApp whenever you get stuck. No question is too small.</p>
        <a className="btn btn-secondary" href="https://wa.me/27000000000" style={{ textDecoration: "none" }}>
          Chat to us on WhatsApp
        </a>
      </div>
    </div>
  );
}
