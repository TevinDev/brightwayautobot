"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  ApiError,
  cancelPlan,
  errorMessage,

  formatRandsShort,
  getBilling,
  getMe,
  getPlans,
  keepPlan,
  startTrial,
  subscribeToPlan,
  type BillingStatus,
  type Checkout,
  type PlanCatalogue,
} from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { clearPlanChoice, readPlanChoice } from "@/lib/plan-choice";
import { Alert, Button, Loading, PageHeader, StatusBadge } from "@/components/ui";
import { Icon } from "@/components/icons";
import { TransferDetails } from "@/components/TransferDetails";

function dateText(iso?: string) {
  return iso ? new Date(iso).toLocaleDateString("en-ZA", { day: "numeric", month: "long", year: "numeric" }) : "";
}

// The plan most customers pick. Matches the "Most popular" badge on the home page.
const POPULAR = "BUSINESS";

export default function BillingPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [businessName, setBusinessName] = useState("");
  const [catalogue, setCatalogue] = useState<PlanCatalogue | null>(null);
  const [billing, setBilling] = useState<BillingStatus | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [picked, setPicked] = useState<string | null>(null);
  const [transfer, setTransfer] = useState<Checkout | null>(null);

  useEffect(() => {
    setPicked(readPlanChoice());
  }, []);

  // Once a trial or subscription exists the choice has done its job.
  const planStarted = billing?.state === "TRIAL" || billing?.state === "ACTIVE" || billing?.state === "PAST_DUE";
  useEffect(() => {
    if (planStarted) clearPlanChoice();
  }, [planStarted]);

  const load = useCallback(async () => {
    const me = await getMe();
    const biz = pickBusiness(me.businesses);
    if (!biz) return;
    setBusinessId(biz.id);
    setBusinessName(biz.name);
    const [plans, status] = await Promise.all([getPlans(), getBilling(biz.id)]);
    setCatalogue(plans);
    setBilling(status);
  }, []);

  useEffect(() => {
    load().catch((e: unknown) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(errorMessage(e));
    });
  }, [load, router]);

  async function run(key: string, action: () => Promise<void>) {
    setBusy(key);
    setError(null);
    try {
      await action();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(null);
    }
  }

  const onTrial = (code: string) =>
    run(`trial-${code}`, async () => {
      setBilling(await startTrial(businessId!, code));
    });

  const onPay = (code: string) =>
    run(`pay-${code}`, async () => {
      const checkout = await subscribeToPlan(businessId!, code);
      if (checkout.manual) {
        setTransfer(checkout);
        return;
      }
      if (checkout.redirectUrl) window.location.href = checkout.redirectUrl;
    });

  if (!catalogue || !billing || !businessId) {
    if (error) {
      return (
        <div className="app-page">
          <Alert kind="error">{error}</Alert>
        </div>
      );
    }
    return <Loading label="Loading your plan…" />;
  }

  const live = billing.state === "TRIAL" || billing.state === "ACTIVE" || billing.state === "PAST_DUE";
  const currentCode = live ? billing.plan?.code : undefined;
  const pickedPlan = !live ? catalogue.plans.find((p) => p.code === picked && p.available) : undefined;

  // One summary of where the plan stands, instead of a stack of messages.
  const summary: { tone: "ok" | "warn" | "error" | "neutral"; badge: string; title: string; text: string } =
    billing.state === "TRIAL"
      ? {
          tone: "ok",
          badge: "Free trial",
          title: `${billing.plan?.name} plan, free trial`,
          text: `${billing.daysLeft} ${billing.daysLeft === 1 ? "day" : "days"} left (ends ${dateText(billing.periodEndsAt)}). Subscribe before it ends to keep your website online. Paying now does not lose any trial days.`,
        }
      : billing.state === "ACTIVE"
        ? {
            tone: billing.cancelAtPeriodEnd ? "warn" : "ok",
            badge: billing.cancelAtPeriodEnd ? "Ending" : "Active",
            title: `${billing.plan?.name} plan`,
            text: billing.cancelAtPeriodEnd
              ? `It ends on ${dateText(billing.periodEndsAt)} and will not renew.`
              : `Paid until ${dateText(billing.periodEndsAt)}. Pay again before then to keep your website online.`,
          }
        : billing.state === "PAST_DUE"
          ? {
              tone: "error",
              badge: "Payment due",
              title: `${billing.plan?.name} plan needs payment`,
              text: `Your website stays online until ${dateText(billing.pausedOn)}, then it is paused. Nothing is deleted.`,
            }
          : billing.state === "EXPIRED"
            ? {
                tone: "error",
                badge: "Paused",
                title: "Your website is paused",
                text: "Choose a plan below to bring it back. Nothing was deleted, and it comes back as soon as you pay.",
              }
            : {
                tone: "neutral",
                badge: "No plan yet",
                title: billing.trialAvailable ? "Start your free trial" : "Choose a plan",
                text: billing.trialAvailable
                  ? `You can build and preview for free. Try any plan free for ${catalogue.trialDays} days to put your website online. No card needed.`
                  : "Choose a plan to put your website online.",
              };
  const trialShare =
    billing.state === "TRIAL" && billing.daysLeft !== undefined && billing.trialDays
      ? Math.max(0, Math.min(1, billing.daysLeft / billing.trialDays))
      : null;

  return (
    <div className="app-page plans-page">
      <PageHeader
        eyebrow={businessName}
        title="My plan"
        subtitle="Each website has its own plan. Prices include VAT. Change or cancel any time."
      />

      {catalogue.testMode ? (
        <Alert kind="info">Test mode: no real money is taken. Payments use a practice checkout page.</Alert>
      ) : null}
      {error ? <Alert kind="error">{error}</Alert> : null}
      {transfer?.bankDetails ? <TransferDetails amountCents={transfer.amountCents} bankDetails={transfer.bankDetails} onClose={() => setTransfer(null)} /> : null}

      <section className={`plan-summary plan-summary-${summary.tone}`} aria-labelledby="plan-summary-title">
        <div className="plan-summary-main">
          <StatusBadge tone={summary.tone}>{summary.badge}</StatusBadge>
          <h2 id="plan-summary-title">{summary.title}</h2>
          <p>{summary.text}</p>
          {trialShare !== null ? (
            <div
              className="plan-meter"
              role="progressbar"
              aria-label="Trial days left"
              aria-valuemin={0}
              aria-valuemax={billing.trialDays}
              aria-valuenow={billing.daysLeft}
            >
              <span style={{ width: `${trialShare * 100}%` }} />
            </div>
          ) : null}
        </div>
        <ul className="plan-facts">
          <li>
            <Icon name="card" size={18} />
            <span>{catalogue.manualPayments ? "Pay by bank transfer (EFT). Card payments are coming soon." : "Pay securely by card or instant EFT."}</span>
          </li>
          <li>
            <Icon name="shield" size={18} />
            <span>Miss a payment and nothing is deleted. Your website comes back as soon as you pay.</span>
          </li>
        </ul>
      </section>

      {pickedPlan ? (
        <Alert kind="info">
          You chose the {pickedPlan.name} plan on our website. It is highlighted below, and you can pick a different one.
        </Alert>
      ) : null}

      <div className="plan-grid">
        {catalogue.plans.map((p) => {
          const isCurrent = currentCode === p.code;
          const canTrial = !live && billing.trialAvailable && p.available;
          const popular = p.code === POPULAR && !isCurrent;
          const classes = ["plan-card", isCurrent ? "plan-current" : "", pickedPlan?.code === p.code ? "plan-pick" : "", popular ? "plan-popular" : ""].join(" ");
          return (
            <div key={p.code} className={classes}>
              {isCurrent ? <span className="plan-ribbon">Your plan</span> : popular ? <span className="plan-ribbon plan-ribbon-popular">Most popular</span> : null}
              <h3>{p.name}</h3>
              <p className="plan-blurb">{p.description}</p>
              <div className="plan-price">
                {formatRandsShort(p.priceCents)}
                <span>/month</span>
              </div>
              <div className="plan-buttons">
                {!p.available ? (
                  <Button disabled variant="secondary" className="btn-block">
                    Coming soon
                  </Button>
                ) : (
                  <>
                    {canTrial ? (
                      <Button className="btn-block" disabled={busy !== null} onClick={() => onTrial(p.code)}>
                        {busy === `trial-${p.code}` ? "Starting…" : `Start ${catalogue.trialDays}-day free trial`}
                      </Button>
                    ) : null}
                    <Button
                      className="btn-block"
                      variant={canTrial || (live && !isCurrent) ? "secondary" : "primary"}
                      disabled={busy !== null}
                      onClick={() => onPay(p.code)}
                    >
                      {busy === `pay-${p.code}`
                        ? catalogue.manualPayments ? "Getting your payment details…" : "Opening checkout…"
                        : isCurrent && billing.state === "ACTIVE"
                          ? "Pay for next month"
                          : isCurrent
                            ? "Subscribe now"
                            : live
                              ? "Switch to this plan"
                              : "Subscribe now"}
                    </Button>
                  </>
                )}
              </div>
              <ul className="plan-features">
                {p.highlights.map((h) => (
                  <li key={h}>
                    <Icon name="check" size={16} />
                    <span>{h}</span>
                  </li>
                ))}
              </ul>
            </div>
          );
        })}
      </div>

      {billing.state === "ACTIVE" ? (
        <div className="plan-cancel">
          {billing.cancelAtPeriodEnd ? (
            <>
              <span>Changed your mind?</span>
              <Button variant="secondary" disabled={busy !== null} onClick={() => run("keep", async () => setBilling(await keepPlan(businessId)))}>
                Keep my plan
              </Button>
            </>
          ) : (
            <>
              <span>Cancelling takes effect at the end of the month you have paid for.</span>
              <Button variant="ghost" disabled={busy !== null} onClick={() => run("cancel", async () => setBilling(await cancelPlan(businessId)))}>
                Cancel at the end of the month
              </Button>
            </>
          )}
        </div>
      ) : null}
    </div>
  );
}
