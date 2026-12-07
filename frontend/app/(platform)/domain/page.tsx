"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ApiError,
  buyDomain,
  connectDomain,
  getMe,
  listDomains,
  payForDomain,
  removeDomain,
  pointDomainAtWebsite,
  suggestDomains,
  verifyDomain,
  type BankDetails,
  type DomainCheckout,
  type DomainSuggestion,
  type DomainView,
} from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { Alert, Button, Card, Field, Loading, PageHeader, StatusBadge } from "@/components/ui";
import { TransferDetails } from "@/components/TransferDetails";

type Mode = "none" | "connect" | "buy";

const money = (cents: number) => `R${(cents / 100).toFixed(2)}`;

function RecordRow({ r }: { r: { purpose: string; type: string; name: string; value: string } }) {
  const [copied, setCopied] = useState(false);
  return (
    <div className="record">
      <strong>{r.purpose}</strong>
      <dl className="record-grid">
        <dt>Type</dt>
        <dd><code>{r.type}</code></dd>
        <dt>Name</dt>
        <dd><code>{r.name}</code></dd>
        <dt>Value</dt>
        <dd><code>{r.value}</code></dd>
      </dl>
      <Button
        variant="secondary"
        type="button"
        onClick={() => {
          navigator.clipboard?.writeText(r.value).then(() => setCopied(true));
        }}
      >
        {copied ? "Copied" : "Copy the value"}
      </Button>
    </div>
  );
}

/** The name the customer typed: free to buy, or clearly taken with the reason. */
function ExactResult({ result, selected, onPick }: { result: DomainSuggestion; selected: boolean; onPick: () => void }) {
  const dot = result.domain.indexOf(".");
  const name = (
    <span className="domain-name">
      {result.domain.slice(0, dot)}
      <strong>{result.domain.slice(dot)}</strong>
    </span>
  );
  if (result.status === "AVAILABLE") {
    return (
      <button type="button" className={`domain-card domain-exact${selected ? " selected" : ""}`} onClick={onPick}>
        <span className="domain-exact-text">
          {name}
          <small>Great news, this name is free.</small>
        </span>
        <span className="domain-price">{money(result.priceCents)}</span>
      </button>
    );
  }
  const why =
    result.status === "TAKEN"
      ? "Someone already owns this name. Choose one of the free names below."
      : result.status === "NOT_SOLD"
        ? `We don't sell ${result.domain.slice(dot)} names yet. Here are names we can register for you.`
        : "We couldn't check this name just now. The free names below are ready to buy.";
  return (
    <div className="domain-card domain-exact taken" role="status">
      <span className="domain-exact-text">
        {name}
        <small>{why}</small>
      </span>
      <span className="domain-price">{result.status === "TAKEN" ? "Taken" : result.status === "NOT_SOLD" ? "Not sold" : "Unknown"}</span>
    </div>
  );
}

export default function DomainPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [me, setMe] = useState<{ name: string; email: string }>({ name: "", email: "" });
  const [emailOn, setEmailOn] = useState(false);
  const [items, setItems] = useState<DomainView[]>([]);
  const [testMode, setTestMode] = useState(false);
  const [mode, setMode] = useState<Mode>("none");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [search, setSearch] = useState<{ domain: string; available: boolean; priceCents: number } | null>(null);
  const [suggestions, setSuggestions] = useState<DomainSuggestion[] | null>(null);
  const [exact, setExact] = useState<DomainSuggestion | null>(null);
  const [transfer, setTransfer] = useState<{ domain: string; amountCents: number; bankDetails: BankDetails } | null>(null);
  const [ready, setReady] = useState(false);

  const reload = useCallback(async (id: string) => {
    const res = await listDomains(id);
    setItems(res.items);
    setTestMode(res.testMode);
  }, []);

  useEffect(() => {
    (async () => {
      const user = await getMe();
      const biz = pickBusiness(user.businesses);
      if (!biz) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(biz.id);
      setMe({ name: user.fullName, email: user.email });
      setEmailOn(!!user.features?.businessEmail);
      await reload(biz.id);
      setReady(true);
    })().catch((e) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(e instanceof Error ? e.message : "We couldn't load your domains.");
    });
  }, [router, reload]);

  async function run(action: () => Promise<unknown>, success?: string) {
    if (!businessId) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      await reload(businessId);
      if (success) setNotice(success);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Something went wrong. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  function onConnect(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const name = String(new FormData(e.currentTarget).get("domain") ?? "");
    run(async () => {
      await connectDomain(businessId!, name);
      setMode("none");
    }, "Almost there. Follow the steps below to finish connecting your domain.");
  }

  async function onSearch(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!businessId) return;
    const name = String(new FormData(e.currentTarget).get("domain") ?? "");
    setBusy(true);
    setError(null);
    setSearch(null);
    try {
      const res = await suggestDomains(businessId, name);
      setExact(res.results.find((r) => r.domain === res.exact) ?? null);
      // Only names that can be bought are offered. The exact name is shown on its own above them.
      setSuggestions(res.results.filter((r) => r.domain !== res.exact && r.status === "AVAILABLE"));
    } catch (err) {
      setSuggestions(null);
      setExact(null);
      setError(err instanceof Error ? err.message : "We couldn't check that domain.");
    } finally {
      setBusy(false);
    }
  }

  function onBuy(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!search || !businessId) return;
    const f = new FormData(e.currentTarget);
    const text = (k: string) => String(f.get(k) ?? "");
    setBusy(true);
    setError(null);
    buyDomain(businessId, {
      domain: search.domain,
      registrantName: text("registrantName"),
      registrantEmail: text("registrantEmail"),
      phone: text("phone"),
      address: text("address"),
      city: text("city"),
      province: text("province"),
      postalCode: text("postalCode"),
      country: "ZA",
      acceptTerms: f.get("acceptTerms") === "on",
    })
      .then((res) => {
        // The domain is only registered once this payment goes through.
        openPayment(res);
        setMode("none");
        setSearch(null);
        setSuggestions(null);
        return reload(businessId);
      })
      .catch((err) => {
        setError(err instanceof Error ? err.message : "Something went wrong. Please try again.");
        setBusy(false);
      });
  }

  /** Card checkout opens the payment page. A bank transfer shows the account and the customer's reference. */
  function openPayment(res: DomainCheckout) {
    if (res.manual && res.bankDetails) {
      setTransfer({ domain: res.domain, amountCents: res.amountCents, bankDetails: res.bankDetails });
      setBusy(false);
      window.scrollTo({ top: 0, behavior: "smooth" });
    } else if (res.checkoutUrl) {
      window.location.href = res.checkoutUrl;
    } else {
      setError("We couldn't open the payment. Please try again.");
      setBusy(false);
    }
  }

  function onPay(domainId: string) {
    if (!businessId) return;
    setBusy(true);
    setError(null);
    payForDomain(businessId, domainId)
      .then(openPayment)
      .catch((err) => {
        setError(err instanceof Error ? err.message : "Something went wrong. Please try again.");
        setBusy(false);
      });
  }

  if (!ready) {
    return error ? (
      <div className="app-page app-page-narrow">
        <Alert kind="error">{error}</Alert>
      </div>
    ) : (
      <Loading label="Loading your domains…" />
    );
  }

  return (
    <div className="app-page app-page-narrow">
      <PageHeader
        eyebrow="Domain"
        title="My domains"
        subtitle={
          <>
            Buy a domain name like <strong>mybusiness.co.za</strong> for your business email, your website, or both.
          </>
        }
        actions={
          <Link href="/website" className="btn btn-secondary">
            Back to my website
          </Link>
        }
      />
      {testMode ? (
        <Alert kind="info">
          <strong>Test mode:</strong> buying a domain is practice only for now. Nothing is registered and no real money is charged.
        </Alert>
      ) : null}
      {error ? <Alert kind="error">{error}</Alert> : null}
      {notice ? <Alert kind="success">{notice}</Alert> : null}
      {transfer ? (
        <TransferDetails
          amountCents={transfer.amountCents}
          bankDetails={transfer.bankDetails}
          whatHappens={`We register ${transfer.domain} in your name as soon as the money reflects in our account, usually within one working day. We hold the name for you for 7 days.`}
          onClose={() => setTransfer(null)}
        />
      ) : null}

      {items.map((d) => (
        <Card key={d.id}>
          <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
            <h3 style={{ margin: 0 }}>{d.domain}</h3>
            <StatusBadge tone={d.status === "ACTIVE" ? "ok" : d.status === "FAILED" ? "error" : "warn"}>{d.statusLabel}</StatusBadge>
          </div>
          {d.status === "AWAITING_PAYMENT" ? (
            <>
              <p>
                Pay {d.priceCents != null ? money(d.priceCents) : ""} for the first year and we register {d.domain} in
                your name.
              </p>
              <Button disabled={busy} onClick={() => onPay(d.id)}>
                {busy ? "Opening payment…" : "Pay now"}
              </Button>{" "}
            </>
          ) : null}
          {d.status === "REGISTERING" ? (
            <Alert kind="info">
              {d.message ?? "We are setting up your domain. This can take a few minutes."}{" "}
              <button type="button" className="btn btn-ghost" onClick={() => businessId && reload(businessId)}>
                Refresh
              </button>
            </Alert>
          ) : null}
          {d.origin === "PURCHASED" && d.status === "ACTIVE" ? (
            <p>
              Registered in the name of <strong>{d.registrantName}</strong>. You own this domain.
              {d.expiresAt ? ` Renews on ${new Date(d.expiresAt).toLocaleDateString("en-ZA")}.` : ""}
            </p>
          ) : null}
          {d.status === "ACTIVE" && d.hasWebsite === false ? (
            <>
              <p>
                {emailOn ? (
                  <>
                    This domain isn&apos;t showing a website. You can set up{" "}
                    <Link href="/email">business email</Link> on it, or use it for your website.
                  </>
                ) : (
                  <>This domain isn&apos;t showing a website yet. You can use it for your website.</>
                )}
              </p>
              <Button
                variant="secondary"
                disabled={busy}
                onClick={() => run(() => pointDomainAtWebsite(businessId!, d.id), `${d.domain} now shows your website.`)}
              >
                Use for my website
              </Button>{" "}
            </>
          ) : null}
          {d.status !== "ACTIVE" && d.records ? (
            <>
              <p>
                Log in where you bought your domain and add these details. This can take a few hours to start working.
                Stuck? <a href="https://wa.me/27000000000">Message us on WhatsApp</a> and we will do it with you.
              </p>
              {d.records.map((r) => (
                <RecordRow key={r.type} r={r} />
              ))}
              {d.note ? <p className="field-help">{d.note}</p> : null}
              {d.message ? <Alert kind="info">{d.message}</Alert> : null}
              <Button disabled={busy} onClick={() => run(() => verifyDomain(businessId!, d.id), undefined)}>
                {busy ? "Checking…" : "Check my domain now"}
              </Button>{" "}
            </>
          ) : null}
          {d.status === "REGISTERING" ? null : (
          <Button
            variant="ghost"
            disabled={busy}
            onClick={() => {
              if (window.confirm(d.status === "AWAITING_PAYMENT" ? `Cancel buying ${d.domain}?` : d.hasWebsite === false ? `Remove ${d.domain} from your account?` : `Disconnect ${d.domain} from your website?`)) {
                run(() => removeDomain(businessId!, d.id), "That domain is disconnected.");
              }
            }}
          >
            {d.status === "AWAITING_PAYMENT" ? "Cancel" : d.hasWebsite === false ? "Remove" : "Disconnect"}
          </Button>
          )}
        </Card>
      ))}

      {mode === "none" ? (
        <>
          {items.length === 0 ? (
            <p className="section-intro">Want your own domain name? Choose an option below.</p>
          ) : (
            <p className="section-intro">Add another domain</p>
          )}
          <div className="option-grid">
            <button type="button" className="option-card" onClick={() => setMode("connect")}>
              <span className="option-title">I already have a domain</span>
              <span className="option-text">Connect a domain you bought somewhere else. We show you exactly what to add.</span>
              <span className="option-cta">Connect my domain →</span>
            </button>
            <button type="button" className="option-card" onClick={() => setMode("buy")}>
              <span className="option-title">I want a new domain</span>
              <span className="option-text">Search for a name and we register it in your name. You always own it.</span>
              <span className="option-cta">Find a domain →</span>
            </button>
          </div>
        </>
      ) : null}

      {mode === "connect" ? (
        <Card>
          <h3>Connect the domain you already own</h3>
          <form onSubmit={onConnect}>
            <Field label="Your domain name" name="domain" id="connect-domain" placeholder="mybusiness.co.za" required />
            <Button type="submit" disabled={busy}>{busy ? "Saving…" : "Continue"}</Button>{" "}
            <Button type="button" variant="ghost" onClick={() => setMode("none")}>Cancel</Button>
          </form>
        </Card>
      ) : null}

      {mode === "buy" ? (
        <Card>
          <h3>Find a new domain</h3>
          <form onSubmit={onSearch}>
            <Field label="Type the name you want" name="domain" id="buy-domain" placeholder="mybusiness" required />
            <Button type="submit" variant="secondary" disabled={busy}>{busy ? "Searching…" : "Search"}</Button>
          </form>
          {exact ? <ExactResult result={exact} selected={search?.domain === exact.domain} onPick={() =>
            setSearch({ domain: exact.domain, available: true, priceCents: exact.priceCents })} /> : null}
          {suggestions && suggestions.length === 0 && exact?.status !== "AVAILABLE" ? (
            <Alert kind="info">We couldn&apos;t find a free name close to this one. Try a different word or add your town, for example capetownsalon.</Alert>
          ) : null}
          {suggestions && suggestions.length > 0 ? (
            <h4 className="domain-subhead">
              {exact?.status === "AVAILABLE" ? "Also available" : "These are available"}
            </h4>
          ) : null}
          {suggestions && suggestions.length > 0 ? (
            <div className="domain-grid" role="list">
              {suggestions.map((s) => {
                const dot = s.domain.indexOf(".");
                const selected = search?.domain === s.domain;
                return (
                  <button
                    key={s.domain}
                    type="button"
                    role="listitem"
                    className={`domain-card${selected ? " selected" : ""}${s.available ? "" : " taken"}`}
                    disabled={!s.available}
                    onClick={() => setSearch({ domain: s.domain, available: true, priceCents: s.priceCents })}
                  >
                    <span className="domain-name">
                      {s.domain.slice(0, dot)}
                      <strong>{s.domain.slice(dot)}</strong>
                    </span>
                    {s.available ? (
                      <span className="domain-price">
                        {money(s.priceCents)}
                      </span>
                    ) : (
                      <span className="domain-price">Taken</span>
                    )}
                  </button>
                );
              })}
            </div>
          ) : null}
          {search?.available ? (
            <form onSubmit={onBuy} style={{ marginTop: 16 }}>
              <Alert kind="success">
                {search.domain} is free: {money(search.priceCents)} for the first year.
              </Alert>
              <p className="field-help">
                The domain is registered in <strong>your</strong> name, so you always own it.
              </p>
              <Field label="Owner's full name" name="registrantName" id="reg-name" defaultValue={me.name} required />
              <Field label="Owner's email" name="registrantEmail" id="reg-email" type="email" defaultValue={me.email} required />
              <Field label="Owner's phone number" name="phone" id="reg-phone" type="tel" placeholder="072 123 4567" required />
              <Field label="Street address" name="address" id="reg-address" required />
              <Field label="Town or city" name="city" id="reg-city" required />
              <Field label="Province" name="province" id="reg-province" placeholder="Gauteng" required />
              <Field label="Postal code" name="postalCode" id="reg-postal" inputMode="numeric" required />
              <label style={{ display: "flex", gap: 8, alignItems: "flex-start", margin: "12px 0" }}>
                <input type="checkbox" name="acceptTerms" style={{ width: 24, height: 24 }} />
                <span>This domain will be registered in my name (or my company&apos;s name).</span>
              </label>
              <Button type="submit" disabled={busy}>{busy ? "Working…" : `Pay ${money(search.priceCents)} and get ${search.domain}`}</Button>{" "}
              <Button type="button" variant="ghost" onClick={() => { setMode("none"); setSearch(null); setSuggestions(null); setExact(null); }}>Cancel</Button>
            </form>
          ) : null}
          {!search ? <Button type="button" variant="ghost" onClick={() => { setMode("none"); setSuggestions(null); setExact(null); }}>Cancel</Button> : null}
        </Card>
      ) : null}
    </div>
  );
}
