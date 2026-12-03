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
  removeDomain,
  searchDomain,
  verifyDomain,
  type DomainView,
} from "@/lib/api";
import { Alert, Button, Card, Field } from "@/components/ui";

type Mode = "none" | "connect" | "buy";

const money = (cents: number) => `R${(cents / 100).toFixed(2)}`;

function RecordRow({ r }: { r: { purpose: string; type: string; name: string; value: string } }) {
  const [copied, setCopied] = useState(false);
  return (
    <div className="card" style={{ margin: "8px 0" }}>
      <strong>{r.purpose}</strong>
      <div style={{ color: "var(--ink-soft)", fontSize: ".9rem" }}>Type: {r.type}</div>
      <div style={{ wordBreak: "break-all" }}>Name: <code>{r.name}</code></div>
      <div style={{ wordBreak: "break-all" }}>Value: <code>{r.value}</code></div>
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

export default function DomainPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [me, setMe] = useState<{ name: string; email: string }>({ name: "", email: "" });
  const [items, setItems] = useState<DomainView[]>([]);
  const [testMode, setTestMode] = useState(false);
  const [mode, setMode] = useState<Mode>("none");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [search, setSearch] = useState<{ domain: string; available: boolean; priceCents: number } | null>(null);
  const [ready, setReady] = useState(false);

  const reload = useCallback(async (id: string) => {
    const res = await listDomains(id);
    setItems(res.items);
    setTestMode(res.testMode);
  }, []);

  useEffect(() => {
    (async () => {
      const user = await getMe();
      const biz = user.businesses[0];
      if (!biz) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(biz.id);
      setMe({ name: user.fullName, email: user.email });
      await reload(biz.id);
      setReady(true);
    })().catch((e) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(e instanceof Error ? e.message : "We couldn't load your addresses.");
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
    }, "Almost there. Follow the steps below to finish connecting your address.");
  }

  async function onSearch(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!businessId) return;
    const name = String(new FormData(e.currentTarget).get("domain") ?? "");
    setBusy(true);
    setError(null);
    try {
      setSearch(await searchDomain(businessId, name));
    } catch (err) {
      setSearch(null);
      setError(err instanceof Error ? err.message : "We couldn't check that address.");
    } finally {
      setBusy(false);
    }
  }

  function onBuy(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!search) return;
    const f = new FormData(e.currentTarget);
    run(async () => {
      await buyDomain(businessId!, {
        domain: search.domain,
        registrantName: String(f.get("registrantName") ?? ""),
        registrantEmail: String(f.get("registrantEmail") ?? ""),
        acceptTerms: f.get("acceptTerms") === "on",
      });
      setMode("none");
      setSearch(null);
    }, "Your new address is ready and connected to your website.");
  }

  if (!ready) {
    return <div className="container-narrow">{error ? <Alert kind="error">{error}</Alert> : <Card>Loading…</Card>}</div>;
  }

  return (
    <div className="container-narrow">
      <h1 style={{ fontSize: "1.5rem" }}>My own website address</h1>
      <p style={{ color: "var(--ink-soft)" }}>
        Use an address like <strong>mybusiness.co.za</strong> instead of the free Brightway one.{" "}
        <Link href="/website">Back to my website</Link>
      </p>
      {testMode ? (
        <Alert kind="info">
          <strong>Test mode:</strong> buying an address is practice only for now. Nothing is bought and no money is charged.
        </Alert>
      ) : null}
      {error ? <Alert kind="error">{error}</Alert> : null}
      {notice ? <Alert kind="success">{notice}</Alert> : null}

      {items.map((d) => (
        <Card key={d.id}>
          <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
            <h3 style={{ margin: 0 }}>{d.domain}</h3>
            <span className={`save-pill ${d.status === "FAILED" ? "error" : ""}`}>{d.statusLabel}</span>
          </div>
          {d.origin === "PURCHASED" ? (
            <p>
              Registered in the name of <strong>{d.registrantName}</strong>. You own this address.
              {d.expiresAt ? ` Renews on ${new Date(d.expiresAt).toLocaleDateString("en-ZA")}.` : ""}
            </p>
          ) : null}
          {d.status !== "ACTIVE" && d.records ? (
            <>
              <p>
                Log in where you bought your address and add these details. This can take a few hours to start working.
                Stuck? <a href="https://wa.me/27000000000">Message us on WhatsApp</a> and we will do it with you.
              </p>
              {d.records.map((r) => (
                <RecordRow key={r.type} r={r} />
              ))}
              {d.note ? <p className="field-help">{d.note}</p> : null}
              {d.message ? <Alert kind="info">{d.message}</Alert> : null}
              <Button disabled={busy} onClick={() => run(() => verifyDomain(businessId!, d.id), undefined)}>
                {busy ? "Checking…" : "Check my address now"}
              </Button>{" "}
            </>
          ) : null}
          <Button
            variant="ghost"
            disabled={busy}
            onClick={() => {
              if (window.confirm(`Disconnect ${d.domain} from your website?`)) {
                run(() => removeDomain(businessId!, d.id), "That address is disconnected.");
              }
            }}
          >
            Disconnect
          </Button>
        </Card>
      ))}

      {items.length === 0 && mode === "none" ? (
        <Card>
          <p>You are using your free Brightway address. Want your own?</p>
        </Card>
      ) : null}

      {mode === "none" ? (
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
          <Button className="btn-lg" onClick={() => setMode("connect")}>I already have an address</Button>
          <Button className="btn-lg" variant="secondary" onClick={() => setMode("buy")}>I want a new address</Button>
        </div>
      ) : null}

      {mode === "connect" ? (
        <Card>
          <h3>Connect the address you already own</h3>
          <form onSubmit={onConnect}>
            <Field label="Your address" name="domain" id="connect-domain" placeholder="mybusiness.co.za" required />
            <Button type="submit" disabled={busy}>{busy ? "Saving…" : "Continue"}</Button>{" "}
            <Button type="button" variant="ghost" onClick={() => setMode("none")}>Cancel</Button>
          </form>
        </Card>
      ) : null}

      {mode === "buy" ? (
        <Card>
          <h3>Find a new address</h3>
          <form onSubmit={onSearch}>
            <Field label="What would you like?" name="domain" id="buy-domain" placeholder="mybusiness.co.za" required />
            <Button type="submit" variant="secondary" disabled={busy}>Check if it is free</Button>
          </form>
          {search && !search.available ? <Alert kind="error">Sorry, {search.domain} is not available. Try another.</Alert> : null}
          {search?.available ? (
            <form onSubmit={onBuy} style={{ marginTop: 16 }}>
              <Alert kind="success">
                {search.domain} is free: {money(search.priceCents)} for the first year.
              </Alert>
              <p className="field-help">
                The address is registered in <strong>your</strong> name, so you always own it.
              </p>
              <Field label="Owner's full name" name="registrantName" id="reg-name" defaultValue={me.name} required />
              <Field label="Owner's email" name="registrantEmail" id="reg-email" type="email" defaultValue={me.email} required />
              <label style={{ display: "flex", gap: 8, alignItems: "flex-start", margin: "12px 0" }}>
                <input type="checkbox" name="acceptTerms" style={{ width: 24, height: 24 }} />
                <span>This address will be registered in my name (or my company&apos;s name).</span>
              </label>
              <Button type="submit" disabled={busy}>{busy ? "Working…" : `Get ${search.domain}`}</Button>{" "}
              <Button type="button" variant="ghost" onClick={() => { setMode("none"); setSearch(null); }}>Cancel</Button>
            </form>
          ) : null}
          {!search ? <Button type="button" variant="ghost" onClick={() => setMode("none")}>Cancel</Button> : null}
        </Card>
      ) : null}
    </div>
  );
}
