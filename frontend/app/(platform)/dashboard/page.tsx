"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ApiError,
  fetchAssetObjectUrl,
  getAnalytics,
  getBilling,
  getEnquiries,
  getMe,
  getWebsite,
  getShop,
  listDomains,
  type Analytics,
  type BillingStatus,
  type DomainView,
  type ShopOverview,
  type SiteView,
} from "@/lib/api";
import { pickBusiness, setActiveBusiness } from "@/lib/active-business";
import { supportWhatsappUrl } from "@/lib/contact";
import { Alert, Button, Loading, StatusBadge } from "@/components/ui";
import { Icon, type IconName } from "@/components/icons";
import ScaledPreview from "@/components/site/ScaledPreview";

const STEP_LABELS: Record<string, string> = {
  BUSINESS_DETAILS: "Tell us about your business",
  LOGO: "Create your logo",
  TEMPLATE: "Choose your website look",
  EDIT: "Make it yours",
  ADDRESS: "Pick your domain",
  PLAN: "Choose your plan",
  DONE: "All set",
};

type Me = Awaited<ReturnType<typeof getMe>>;

function domainTone(status: string): "ok" | "warn" | "error" {
  if (status === "ACTIVE") return "ok";
  if (status === "FAILED") return "error";
  return "warn";
}

function greeting() {
  const h = new Date().getHours();
  return h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
}

function initials(name: string) {
  const words = name.replace(/[^A-Za-z0-9\u00C0-\u024F ]/g, " ").trim().split(/\s+/).filter(Boolean);
  return (words.length > 1 ? words[0][0] + words[1][0] : (words[0] ?? "?").slice(0, 2)).toUpperCase();
}

/** A small line chart of daily page views. Decorative: the number next to it carries the meaning. */
function Sparkline({ points }: { points: number[] }) {
  if (points.length < 2) return null;
  const w = 160;
  const h = 44;
  const max = Math.max(...points, 1);
  const step = w / (points.length - 1);
  const xy = points.map((v, i) => [i * step, h - 4 - (v / max) * (h - 8)]);
  const line = xy.map(([x, y], i) => `${i ? "L" : "M"}${x.toFixed(1)},${y.toFixed(1)}`).join(" ");
  return (
    <svg className="spark" viewBox={`0 0 ${w} ${h}`} preserveAspectRatio="none" aria-hidden="true">
      <path d={`${line} L${w},${h} L0,${h} Z`} className="spark-fill" />
      <path d={line} className="spark-line" />
    </svg>
  );
}

function StatTile({ icon, label, value, note, href, tone }: {
  icon: IconName;
  label: string;
  value: React.ReactNode;
  note?: React.ReactNode;
  href: string;
  tone?: "green" | "blue" | "amber" | "violet";
}) {
  return (
    <Link href={href} className={`tile tile-${tone ?? "green"}`}>
      <span className="tile-icon"><Icon name={icon} /></span>
      <span className="tile-label">{label}</span>
      <span className="tile-value">{value}</span>
      {note ? <span className="tile-note">{note}</span> : null}
    </Link>
  );
}

export default function DashboardPage() {
  const router = useRouter();
  const [me, setMe] = useState<Me | null>(null);
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [site, setSite] = useState<SiteView | null>(null);
  const [domains, setDomains] = useState<DomainView[]>([]);
  const [stats, setStats] = useState<Analytics | null>(null);
  const [billing, setBilling] = useState<BillingStatus | null>(null);
  const [shop, setShop] = useState<ShopOverview | null>(null);
  const [newMessages, setNewMessages] = useState(0);
  const [images, setImages] = useState<Record<string, string>>({});
  const [copied, setCopied] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const whatsapp = supportWhatsappUrl();

  useEffect(() => {
    (async () => {
      const user = await getMe();
      setMe(user);
      const biz = pickBusiness(user.businesses);
      if (!biz) return;
      setBusinessId(biz.id);
      const [website, doms, analytics, shopView, plan, inbox] = await Promise.all([
        getWebsite(biz.id),
        listDomains(biz.id).then((r) => r.items),
        getAnalytics(biz.id, 30),
        getShop(biz.id).catch(() => null), // the dashboard still works if the shop can't load
        getBilling(biz.id).catch(() => null),
        getEnquiries(biz.id).catch(() => null),
      ]);
      setSite(website);
      setDomains(doms);
      setStats(analytics);
      setBilling(plan);
      setShop(shopView);
      setNewMessages(inbox?.newCount ?? 0);
    })().catch((e: unknown) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(e instanceof Error ? e.message : "Something went wrong.");
    });
  }, [router]);

  // Pictures on the website need a signed-in request, so the miniature loads them one by one.
  useEffect(() => {
    if (!site || !businessId) return;
    let cancelled = false;
    for (const id of site.assetIds ?? []) {
      fetchAssetObjectUrl(businessId, id).then((url) => {
        if (url && !cancelled) setImages((m) => ({ ...m, [id]: url }));
      });
    }
    return () => {
      cancelled = true;
    };
  }, [site, businessId]);
  const imageUrl = useCallback((id: string) => images[id], [images]);

  if (error) {
    return (
      <div className="app-page">
        <Alert kind="error">{error}</Alert>
      </div>
    );
  }
  if (!me) return <Loading label="Loading your dashboard…" />;

  const business = pickBusiness(me.businesses);
  const activeDomain = domains.find((d) => d.status === "ACTIVE");
  const address = activeDomain ? activeDomain.domain : site ? `${site.subdomain}.brightwaydigital.co.za` : null;
  const live = site?.status === "PUBLISHED";
  const statusTone = site?.suspended ? "error" : live ? "ok" : "neutral";
  const statusText = site?.suspended ? "Paused" : live ? "Live" : "Not published yet";
  const planLive = billing?.state === "ACTIVE" || billing?.state === "TRIAL" || billing?.state === "PAST_DUE";
  const shareText = address ? `Have a look at our website: https://${address}` : "";

  const checklist: { done: boolean; label: string; href: string; cta: string }[] = site
    ? [
        { done: Boolean(site.brand?.logoAssetId), label: "Add your logo", href: "/brand", cta: "Add logo" },
        { done: Boolean(site.business.whatsapp), label: "Add your WhatsApp number", href: "/website", cta: "Add number" },
        { done: live, label: "Publish your website", href: "/website", cta: "Publish" },
        { done: planLive, label: "Choose a plan to stay online", href: "/billing", cta: "See plans" },
        { done: Boolean(activeDomain), label: "Get your own domain", href: "/domain", cta: "Find a domain" },
      ]
    : [];
  const doneCount = checklist.filter((c) => c.done).length;

  return (
    <div className="app-page dash">
      <header className="dash-head">
        <div>
          <span className="page-eyebrow">{business?.name ?? "Your business"}</span>
          <h1 className="page-title">
            {greeting()}, {me.fullName.split(" ")[0]}
          </h1>
          <p className="page-subtitle">Here is how your business is doing online.</p>
        </div>
        <div className="page-actions">
          {live && site ? (
            <Link href={`/site/${site.subdomain}`} target="_blank" className="btn btn-secondary">
              <Icon name="external" size={18} /> View live site
            </Link>
          ) : null}
          <Button onClick={() => router.push("/website")}>
            <Icon name="edit" size={18} /> {site ? "Edit website" : "Build my website"}
          </Button>
        </div>
      </header>

      {billing?.state === "TRIAL" ? (
        <Alert kind="info">
          Free trial: {billing.daysLeft} {billing.daysLeft === 1 ? "day" : "days"} left on {billing.plan?.name}.{" "}
          <Link href="/billing">Subscribe</Link> before it ends to keep your website online.
        </Alert>
      ) : null}
      {billing && (billing.state === "NONE" || billing.state === "EXPIRED") ? (
        <Alert kind={billing.state === "EXPIRED" ? "error" : "info"}>
          {billing.state === "EXPIRED"
            ? "Your plan has ended, so your website is offline. "
            : billing.trialAvailable
              ? "Your website is not online yet. "
              : "Choose a plan to put your website online. "}
          <Link href="/billing">{billing.trialAvailable ? "Start your free 7-day trial" : "Choose a plan"}</Link>
        </Alert>
      ) : null}
      {billing?.state === "PAST_DUE" ? (
        <Alert kind="error">
          Payment is due. Your website stays online for a few more days, then it is paused.{" "}
          <Link href="/billing">Pay now</Link>
        </Alert>
      ) : null}

      {!me.onboarding.completed && !site ? (
        <div className="panel panel-highlight">
          <div>
            <span className="panel-label">Next step</span>
            <h2 className="panel-title">{STEP_LABELS[me.onboarding.currentStep] ?? me.onboarding.currentStep}</h2>
            <p className="panel-text">Pick up where you left off. Everything you have done so far is saved.</p>
          </div>
          <Button className="btn-lg" onClick={() => router.push("/onboarding")}>
            Continue setup
          </Button>
        </div>
      ) : null}

      {site ? (
        <section className="dash-hero" aria-labelledby="dash-hero-title">
          <div className="dash-hero-text">
            <StatusBadge tone={statusTone}>{statusText}</StatusBadge>
            <h2 id="dash-hero-title">
              {site.suspended
                ? "Your website is paused"
                : live
                  ? "Your website is live"
                  : "Your website is ready to publish"}
            </h2>
            <p>
              {site.suspended
                ? "Visitors can't see it right now. Nothing was deleted."
                : live
                  ? site.hasUnpublishedChanges
                    ? "You have changes that visitors can't see yet. Publish them when you're ready."
                    : "Share your link so customers can find you."
                  : "Check how it looks, then publish it so customers can find you."}
            </p>
            {site.suspended && whatsapp ? (
              <p>
                <a href={whatsapp}>Message us on WhatsApp</a> and we will help.
              </p>
            ) : null}

            {address ? (
              <div className="dash-address">
                <Icon name="globe" size={18} />
                <span className="dash-address-value">{address}</span>
                <button
                  type="button"
                  className="dash-icon-btn"
                  aria-label={copied ? "Copied" : "Copy website link"}
                  onClick={() =>
                    navigator.clipboard?.writeText(`https://${address}`).then(() => {
                      setCopied(true);
                      setTimeout(() => setCopied(false), 2000);
                    })
                  }
                >
                  <Icon name={copied ? "check" : "copy"} size={17} />
                </button>
              </div>
            ) : null}
            <span className="visually-hidden" role="status">{copied ? "Link copied" : ""}</span>

            <div className="dash-hero-actions">
              {live && address ? (
                <a
                  className="btn btn-primary"
                  href={`https://wa.me/?text=${encodeURIComponent(shareText)}`}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <Icon name="share" size={18} /> Share on WhatsApp
                </a>
              ) : (
                <Button onClick={() => router.push("/website")}>Check and publish</Button>
              )}
            </div>
            <div className="dash-hero-links">
              <Link href="/brand">Logo and colours</Link>
              <Link href="/domain">My own domain</Link>
              <Link href="/enquiries">Messages</Link>
            </div>
          </div>

          <div className="dash-preview">
            <div className="dash-browser">
              <div className="dash-browser-bar" aria-hidden="true">
                <i /><i /><i />
                <span>{address}</span>
              </div>
              <ScaledPreview site={site} imageUrl={imageUrl} ratio={0.62} label={`Preview of ${site.business.name}'s website`} />
            </div>
          </div>
        </section>
      ) : (
        <section className="dash-hero dash-hero-empty">
          <div className="dash-hero-text">
            <h2>Let&apos;s build your website</h2>
            <p>Pick a look, change the words and pictures, and publish. It only takes a few minutes.</p>
            <div className="dash-hero-actions">
              <Button className="btn-lg" onClick={() => router.push("/website")}>Build my website</Button>
            </div>
          </div>
        </section>
      )}

      <div className="tiles">
        <StatTile
          icon="eye"
          label="Visitors"
          tone="green"
          href="/dashboard#visitors"
          value={stats?.totalViews.toLocaleString("en-ZA") ?? "0"}
          note={`page views, last ${stats?.days ?? 30} days`}
        />
        <StatTile
          icon="message"
          label="New messages"
          tone="blue"
          href="/enquiries"
          value={newMessages}
          note={newMessages > 0 ? "Waiting for your reply" : "All caught up"}
        />
        {shop?.available ? (
          <StatTile
            icon="bag"
            label="New orders"
            tone="amber"
            href="/shop"
            value={shop.enabled ? shop.counts.newOrders : "–"}
            note={shop.enabled ? "From your online shop" : "Your shop is closed"}
          />
        ) : (
          <StatTile icon="globe" label="Domains" tone="amber" href="/domain" value={domains.length} note={activeDomain ? activeDomain.domain : "Using the free domain"} />
        )}
        <StatTile
          icon="card"
          label="My plan"
          tone="violet"
          href="/billing"
          value={<span className="tile-value-text">{planLive ? billing?.plan?.name : "No plan yet"}</span>}
          note={
            billing?.state === "TRIAL"
              ? `Trial: ${billing.daysLeft} ${billing.daysLeft === 1 ? "day" : "days"} left`
              : billing?.state === "ACTIVE"
                ? "Active"
                : billing?.state === "PAST_DUE"
                  ? "Payment due"
                  : "Start your free trial"
          }
        />
      </div>

      <div className="dash-cols">
        <div className="dash-col">
          <section className="panel" id="visitors">
            <div className="panel-head">
              <h2 className="panel-title">Visitors</h2>
              <span className="panel-meta">Last {stats?.days ?? 30} days</span>
            </div>
            {stats?.hasData ? (
              <>
                <div className="visits">
                  <div className="stat">
                    <span className="stat-value">{stats.totalViews.toLocaleString("en-ZA")}</span>
                    <span className="stat-label">page views</span>
                  </div>
                  <Sparkline points={stats.daily.map((d) => d.views)} />
                </div>
                <ul className="list-rows">
                  {stats.topPages.map((p) => (
                    <li key={p.path}>
                      <span>{p.path === "/" ? "Home page" : p.path}</span>
                      <strong>{p.views}</strong>
                    </li>
                  ))}
                </ul>
              </>
            ) : (
              <div className="empty-state">
                <span className="empty-icon"><Icon name="eye" size={22} /></span>
                <p>
                  {live
                    ? "No visitors yet. Share your website link on WhatsApp to get your first visitors."
                    : "Publish your website to start counting visitors."}
                </p>
              </div>
            )}
          </section>

          <section className="panel">
            <div className="panel-head">
              <h2 className="panel-title">My own domain</h2>
              <Link href="/domain" className="panel-link">
                {domains.length > 0 ? "Manage" : "Add a domain"} <Icon name="arrow" size={16} />
              </Link>
            </div>
            {domains.length > 0 ? (
              <ul className="list-rows">
                {domains.map((d) => (
                  <li key={d.id}>
                    <span className="row-main">
                      <span className="row-icon"><Icon name="globe" size={17} /></span>
                      <strong className="truncate">{d.domain}</strong>
                    </span>
                    <StatusBadge tone={domainTone(d.status)}>{d.statusLabel}</StatusBadge>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="panel-text">Use a name like mybusiness.co.za instead of the free Brightway domain.</p>
            )}
          </section>
        </div>

        <div className="dash-col">
          {checklist.length > 0 && doneCount < checklist.length ? (
            <section className="panel">
              <div className="panel-head">
                <h2 className="panel-title">Get more customers</h2>
                <span className="panel-meta">{doneCount} of {checklist.length} done</span>
              </div>
              <div
                className="progress"
                role="progressbar"
                aria-valuemin={0}
                aria-valuemax={checklist.length}
                aria-valuenow={doneCount}
                aria-label="Setup progress"
              >
                <span style={{ width: `${(doneCount / checklist.length) * 100}%` }} />
              </div>
              <ul className="checklist">
                {checklist.map((c) => (
                  <li key={c.label} className={c.done ? "done" : ""}>
                    <span className="checklist-dot" aria-hidden="true">{c.done ? <Icon name="check" size={14} /> : null}</span>
                    <span className="checklist-label">
                      {c.label}
                      {c.done ? <span className="visually-hidden"> (done)</span> : null}
                    </span>
                    {c.done ? null : (
                      <Link href={c.href} className="checklist-cta">{c.cta}</Link>
                    )}
                  </li>
                ))}
              </ul>
            </section>
          ) : null}

          {shop?.available ? (
            <section className="panel">
              <div className="panel-head">
                <h2 className="panel-title">Online shop</h2>
                <StatusBadge tone={shop.enabled ? "ok" : "neutral"}>{shop.enabled ? "Open" : "Closed"}</StatusBadge>
              </div>
              <p className="panel-text">
                {shop.enabled
                  ? `${shop.counts.newOrders} new ${shop.counts.newOrders === 1 ? "order" : "orders"} waiting.`
                  : "Add products and your bank account, then open your shop."}
              </p>
              <div className="panel-actions">
                <Link href="/shop" className="btn btn-secondary">
                  {shop.enabled ? "See orders" : "Set up my shop"}
                </Link>
              </div>
            </section>
          ) : null}

          {me.businesses.length > 1 || me.addWebsite.allowed ? (
            <section className="panel">
              <div className="panel-head">
                <h2 className="panel-title">Your websites</h2>
                <span className="panel-meta">{me.businesses.length} on your account</span>
              </div>
              <ul className="list-rows">
                {me.businesses.map((b) => (
                  <li key={b.id}>
                    <span className="row-main">
                      <span className="biz-avatar biz-avatar-sm" aria-hidden="true">{initials(b.name)}</span>
                      <strong className="truncate">{b.name}</strong>
                    </span>
                    {b.id === business?.id ? (
                      <StatusBadge tone="ok">Viewing</StatusBadge>
                    ) : (
                      <button
                        type="button"
                        className="panel-link"
                        onClick={() => {
                          setActiveBusiness(b.id);
                          window.location.reload();
                        }}
                      >
                        Switch <Icon name="arrow" size={16} />
                      </button>
                    )}
                  </li>
                ))}
              </ul>
              <Link href="/websites/new" className="add-row">
                <Icon name="plus" size={18} /> Add another website
              </Link>
              <p className="panel-note panel-note-plain">
                Each website has its own logo, shop, domain and plan. A new website is free to build.
              </p>
            </section>
          ) : null}

          {whatsapp ? (
            <section className="panel panel-dark help-card">
              <span className="help-icon"><Icon name="help" size={22} /></span>
              <h2 className="panel-title">Need help?</h2>
              <p className="panel-text">Our team is on WhatsApp whenever you get stuck. No question is too small.</p>
              <div className="panel-actions">
                <a className="btn btn-primary" href={whatsapp}>
                  Chat to us on WhatsApp
                </a>
              </div>
            </section>
          ) : null}
        </div>
      </div>
    </div>
  );
}
