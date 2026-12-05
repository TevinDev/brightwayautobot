"use client";

import { useCallback, useEffect, useState } from "react";
import { adminOverview, type AdminOverview as Data } from "@/lib/api";
import { Alert, Button, Loading, StatusBadge } from "@/components/ui";

type Go = (tab: "support" | "payments" | "customers") => void;

const rands = (cents: number) => `R${Math.round(cents / 100).toLocaleString("en-ZA")}`;
const num = (n: number) => n.toLocaleString("en-ZA");

/** "3 h ago", "2 days ago". Tickets that have waited longest should be easy to spot. */
function ago(iso: string): string {
  const mins = Math.max(0, Math.round((Date.now() - Date.parse(iso)) / 60000));
  if (mins < 1) return "just now";
  if (mins < 60) return `${mins} min ago`;
  const hours = Math.round(mins / 60);
  if (hours < 24) return `${hours} h ago`;
  const days = Math.round(hours / 24);
  return `${days} ${days === 1 ? "day" : "days"} ago`;
}

const TICKET_STATUS: Record<string, string> = { OPEN: "Open", IN_PROGRESS: "In progress", RESOLVED: "Resolved" };

function Stat({ label, value, note, tone }: { label: string; value: string; note?: string; tone?: "warn" | "ok" }) {
  return (
    <div className={`ov-stat ${tone ? `ov-${tone}` : ""}`}>
      <span className="ov-stat-label">{label}</span>
      <strong className="ov-stat-value">{value}</strong>
      {note ? <span className="ov-stat-note">{note}</span> : null}
    </div>
  );
}

/** New customers per day for the last 30 days. Drawn with plain elements so it follows the app theme. */
function Signups({ days }: { days: { day: string; signups: number }[] }) {
  const max = Math.max(1, ...days.map((d) => d.signups));
  const total = days.reduce((n, d) => n + d.signups, 0);
  return (
    <div role="img" aria-label={`${total} new customers in the last ${days.length} days`}>
      <div className="ov-chart" aria-hidden="true">
        {days.map((d) => (
          <span key={d.day} className="ov-bar-col" title={`${d.day}: ${d.signups} ${d.signups === 1 ? "signup" : "signups"}`}>
            <i style={{ height: `${Math.max(d.signups ? 8 : 2, (d.signups / max) * 100)}%` }} className={d.signups ? "" : "empty"} />
          </span>
        ))}
      </div>
      <div className="ov-chart-axis" aria-hidden="true">
        <span>{days[0]?.day.slice(5)}</span>
        <span>today</span>
      </div>
    </div>
  );
}

export default function AdminOverview({ go }: { go: Go }) {
  const [data, setData] = useState<Data | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setData(await adminOverview());
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't load the overview.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
    // Keep the numbers fresh while someone leaves the page open.
    const timer = setInterval(load, 60_000);
    return () => clearInterval(timer);
  }, [load]);

  if (error && !data) return <Alert kind="error">{error}</Alert>;
  if (!data) return <Loading label="Loading the overview…" />;

  const { customers: c, plans, revenue, websites, tickets, usage } = data;
  const growth = c.previous30Days === 0 ? null : Math.round(((c.last30Days - c.previous30Days) / c.previous30Days) * 100);
  const planMax = Math.max(1, ...(plans ?? []).map((p) => p.paying + p.trial + p.pastDue), c.onNoPlan);

  return (
    <div className="ov">
      <div className="ov-head">
        <span className="muted-inline">Updated {new Date(data.generatedAt).toLocaleTimeString("en-ZA", { timeStyle: "short" })}</span>
        <Button type="button" variant="secondary" onClick={load} disabled={loading}>
          {loading ? "Refreshing…" : "Refresh"}
        </Button>
      </div>
      {error ? <Alert kind="error">{error}</Alert> : null}

      {tickets ? (
        <section className="ov-section">
          <div className="ov-section-head">
            <h2>Support tickets</h2>
            <Button type="button" variant="secondary" onClick={() => go("support")}>Open the support queue</Button>
          </div>
          {tickets.waitingForUs > 0 ? (
            <Alert kind="info">
              {tickets.waitingForUs} {tickets.waitingForUs === 1 ? "ticket is" : "tickets are"} waiting for a reply from us.
              {tickets.oldestOpenSince ? ` The oldest open ticket is ${ago(tickets.oldestOpenSince)}.` : ""}
            </Alert>
          ) : (
            <Alert kind="success">Every ticket has had a reply. Nothing is waiting for us.</Alert>
          )}
          <div className="ov-stats">
            <Stat label="Waiting for us" value={num(tickets.waitingForUs)} tone={tickets.waitingForUs > 0 ? "warn" : "ok"} />
            <Stat label="Open" value={num(tickets.open)} />
            <Stat label="In progress" value={num(tickets.inProgress)} />
            <Stat label="Resolved, last 7 days" value={num(tickets.resolvedLast7Days)} />
          </div>
          {tickets.recent.length > 0 ? (
            <ul className="ov-tickets">
              {tickets.recent.map((t) => (
                <li key={t.id}>
                  <button type="button" onClick={() => go("support")}>
                    <span className="ov-ticket-main">
                      <strong>{t.subject}</strong>
                      <small>{t.businessName} · updated {ago(t.updatedAt)}</small>
                    </span>
                    {t.waitingForUs ? <StatusBadge tone="warn">Waiting for us</StatusBadge> : null}
                    <StatusBadge tone={t.status === "OPEN" ? "error" : "neutral"}>{TICKET_STATUS[t.status] ?? t.status}</StatusBadge>
                  </button>
                </li>
              ))}
            </ul>
          ) : null}
        </section>
      ) : null}

      <section className="ov-section">
        <div className="ov-section-head">
          <h2>Customers</h2>
          <Button type="button" variant="secondary" onClick={() => go("customers")}>Find a customer</Button>
        </div>
        <div className="ov-stats">
          <Stat label="Customers" value={num(c.total)} note={`${num(c.verified)} verified, ${num(c.unverified)} not yet`} />
          <Stat label="New, last 7 days" value={num(c.last7Days)} />
          <Stat
            label="New, last 30 days"
            value={num(c.last30Days)}
            note={growth === null ? undefined : `${growth >= 0 ? "+" : ""}${growth}% on the 30 days before`}
          />
          <Stat label="Businesses" value={num(c.businesses)} note={`${num(c.onNoPlan)} on no plan`} />
        </div>
        <div className="ov-card">
          <h3>Sign-ups per day</h3>
          <Signups days={c.signupsPerDay} />
        </div>
      </section>

      {plans && revenue ? (
        <section className="ov-section">
          <div className="ov-section-head">
            <h2>Plans and revenue</h2>
            <Button type="button" variant="secondary" onClick={() => go("payments")}>
              Payments{revenue.paymentsAwaitingConfirmation > 0 ? ` (${revenue.paymentsAwaitingConfirmation} to confirm)` : ""}
            </Button>
          </div>
          <div className="ov-stats">
            <Stat label="Monthly recurring revenue" value={rands(revenue.mrrCents)} note={`${num(revenue.payingCustomers)} paying`} />
            <Stat label="Collected, last 30 days" value={rands(revenue.collectedLast30DaysCents)} />
            <Stat label="On a free trial" value={num(revenue.onTrial)} />
            <Stat
              label="At risk"
              value={num(revenue.pastDue + revenue.cancellingAtPeriodEnd)}
              tone={revenue.pastDue + revenue.cancellingAtPeriodEnd > 0 ? "warn" : undefined}
              note={`${num(revenue.pastDue)} past due, ${num(revenue.cancellingAtPeriodEnd)} cancelling`}
            />
          </div>
          <div className="ov-card">
            <h3>Customers on each plan</h3>
            <ul className="ov-plans">
              {plans.map((p) => {
                const total = p.paying + p.trial + p.pastDue;
                return (
                  <li key={p.code}>
                    <div className="ov-plan-name">
                      <strong>{p.name}</strong>
                      <span>{num(total)} {total === 1 ? "customer" : "customers"}{p.mrrCents > 0 ? ` · ${rands(p.mrrCents)} a month` : ""}</span>
                    </div>
                    <div className="ov-meter" role="img" aria-label={`${p.paying} paying, ${p.trial} on trial, ${p.pastDue} past due`}>
                      <i className="paying" style={{ width: `${(p.paying / planMax) * 100}%` }} />
                      <i className="trial" style={{ width: `${(p.trial / planMax) * 100}%` }} />
                      <i className="pastdue" style={{ width: `${(p.pastDue / planMax) * 100}%` }} />
                    </div>
                    <div className="ov-plan-split">{p.paying} paying · {p.trial} trial · {p.pastDue} past due</div>
                  </li>
                );
              })}
              <li>
                <div className="ov-plan-name">
                  <strong>No plan yet</strong>
                  <span>{num(c.onNoPlan)} {c.onNoPlan === 1 ? "business" : "businesses"}</span>
                </div>
                <div className="ov-meter"><i className="none" style={{ width: `${(c.onNoPlan / planMax) * 100}%` }} /></div>
                <div className="ov-plan-split">Signed up but not on a trial or paid plan</div>
              </li>
            </ul>
            <div className="ov-legend" aria-hidden="true">
              <span><i className="paying" /> Paying</span>
              <span><i className="trial" /> Trial</span>
              <span><i className="pastdue" /> Past due</span>
            </div>
          </div>
        </section>
      ) : null}

      {websites ? (
        <section className="ov-section">
          <div className="ov-section-head"><h2>Websites</h2></div>
          <div className="ov-stats">
            <Stat label="Websites" value={num(websites.total)} note={`${num(websites.createdLast7Days)} created in the last 7 days`} />
            <Stat label="Published" value={num(websites.published)} />
            <Stat label="Still drafts" value={num(websites.drafts)} />
            <Stat label="Paused by us" value={num(websites.suspended)} tone={websites.suspended > 0 ? "warn" : undefined} />
          </div>
        </section>
      ) : null}

      {usage ? (
        <section className="ov-section">
          <div className="ov-section-head"><h2>Activity</h2></div>
          <div className="ov-stats">
            <Stat label="AI website drafts this month" value={num(usage.aiDraftsThisMonth)} />
            <Stat label="Messages sent through customer websites, last 7 days" value={num(usage.enquiriesLast7Days)} />
          </div>
        </section>
      ) : null}
    </div>
  );
}
