"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ApiError,
  checkEmailSetup,
  getEmailSetup,
  getMe,
  type EmailDomain,
  type EmailProvider,
  type EmailRecord,
} from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { Alert, Button, Card, Loading, PageHeader, StatusBadge } from "@/components/ui";

function RecordRow({ r }: { r: EmailRecord }) {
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
        {r.priority != null ? (
          <>
            <dt>Priority</dt>
            <dd><code>{r.priority}</code></dd>
          </>
        ) : null}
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

function whatsappLink(domain: string, provider: string) {
  const text = `Hi, please add the email records for ${provider} on my domain ${domain}.`;
  return `https://wa.me/27000000000?text=${encodeURIComponent(text)}`;
}

export default function EmailPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [domains, setDomains] = useState<EmailDomain[]>([]);
  const [providers, setProviders] = useState<EmailProvider[]>([]);
  const [open, setOpen] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [ready, setReady] = useState(false);
  // Business email is switched off by the Brightway team (Admin > Settings) while there is no provider.
  const [onHold, setOnHold] = useState(false);

  const load = useCallback(async (id: string) => {
    const res = await getEmailSetup(id);
    setDomains(res.domains);
    setProviders(res.providers);
  }, []);

  useEffect(() => {
    (async () => {
      const me = await getMe();
      const biz = pickBusiness(me.businesses);
      if (!biz) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(biz.id);
      if (!me.features?.businessEmail) {
        setOnHold(true);
        return;
      }
      await load(biz.id);
      setReady(true);
    })().catch((e) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else if (e instanceof ApiError && e.status === 404) setOnHold(true);
      else setError(e instanceof Error ? e.message : "We couldn't load your email setup.");
    });
  }, [router, load]);

  async function onCheck(domainId: string) {
    if (!businessId) return;
    setBusy(domainId);
    setError(null);
    try {
      const updated = await checkEmailSetup(businessId, domainId);
      setDomains((list) => list.map((d) => (d.id === domainId ? updated : d)));
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't check that domain. Please try again.");
    } finally {
      setBusy(null);
    }
  }

  if (onHold) {
    return (
      <div className="app-page app-page-narrow">
        <PageHeader eyebrow="Email" title="Business email is coming later" />
        <Card>
          <p>
            We don&apos;t offer email addresses on your own domain yet. Your website and domain work without it.
          </p>
          <div className="panel-actions">
            <Link href="/domain" className="btn btn-secondary">My domain</Link>
            <Link href="/dashboard" className="btn btn-ghost">Back to dashboard</Link>
          </div>
        </Card>
      </div>
    );
  }

  if (!ready) {
    return error ? (
      <div className="app-page app-page-narrow">
        <Alert kind="error">{error}</Alert>
      </div>
    ) : (
      <Loading label="Loading your email setup…" />
    );
  }

  return (
    <div className="app-page app-page-narrow">
      <PageHeader
        eyebrow="Email"
        title="Email on my own domain"
        subtitle={
          <>
            Get addresses like <strong>info@mybusiness.co.za</strong> so customers see a professional business name.
          </>
        }
        actions={
          <Link href="/domain" className="btn btn-secondary">
            My domain
          </Link>
        }
      />
      {error ? <Alert kind="error">{error}</Alert> : null}

      {domains.length === 0 ? (
        <Card>
          <h3>First you need your own domain</h3>
          <p>
            Business email uses your own domain name. Connect or buy one, then come back here and we will show you
            how to set up your email.
          </p>
          <Button onClick={() => router.push("/domain")}>Get my own domain</Button>
        </Card>
      ) : null}

      {domains.map((d) => (
        <Card key={d.id}>
          <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
            <h3 style={{ margin: 0 }}>{d.domain}</h3>
            <StatusBadge tone={d.hasEmail ? (d.spfCount > 1 ? "warn" : "ok") : "neutral"}>
              {d.hasEmail ? d.detectedLabel : "No email yet"}
            </StatusBadge>
          </div>
          <p>{d.summary}</p>
          {d.hasEmail && !d.spfFound ? (
            <Alert kind="info">
              We can&apos;t see an SPF record. Without it, your email is more likely to land in your customers&apos; spam folders.
            </Alert>
          ) : null}
          {d.dnsManagedByUs ? (
            <p className="field-help">
              You bought this domain through Brightway, so we look after its settings. Choose an option below, then
              tap <strong>Ask us to set it up</strong> and we will add the records for you.
            </p>
          ) : null}
          <Button variant="secondary" disabled={busy !== null} onClick={() => onCheck(d.id)}>
            {busy === d.id ? "Checking…" : "Check my email setup"}
          </Button>
        </Card>
      ))}

      {domains.length > 0 ? (
        <>
          <p className="section-intro">Choose how you want to get email</p>
          {providers.map((p) => (
            <Card key={p.code}>
              <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
                <h3 style={{ margin: 0 }}>{p.name}</h3>
                <StatusBadge tone="neutral">{p.price}</StatusBadge>
              </div>
              <p>{p.description}</p>
              <Button variant="secondary" onClick={() => setOpen(open === p.code ? null : p.code)}>
                {open === p.code ? "Hide the steps" : "Show me the steps"}
              </Button>
              {open === p.code ? (
                <div style={{ marginTop: 16 }}>
                  <ol>
                    {p.steps.map((s) => (
                      <li key={s}>{s}</li>
                    ))}
                  </ol>
                  <p>
                    <a className="btn btn-secondary" href={p.orderUrl} target="_blank" rel="noopener noreferrer">
                      Go to {p.name}
                    </a>
                  </p>
                  {p.records.length > 0 ? (
                    <>
                      <p>
                        Add these in the place where your domain&apos;s settings are managed. It can take a few hours
                        to start working.
                      </p>
                      {p.records.map((r) => (
                        <RecordRow key={`${r.type}-${r.value}`} r={r} />
                      ))}
                      {p.note ? <p className="field-help">{p.note}</p> : null}
                    </>
                  ) : null}
                  <p>
                    Stuck, or your domain is managed by us?{" "}
                    {domains.slice(0, 3).map((d) => (
                      <a
                        key={d.id}
                        className="btn btn-ghost"
                        href={whatsappLink(d.domain, p.name)}
                        target="_blank"
                        rel="noopener noreferrer"
                      >
                        Ask us to set it up for {d.domain}
                      </a>
                    ))}
                  </p>
                </div>
              ) : null}
            </Card>
          ))}
          <p className="field-help">
            If your domain already has email somewhere else, adding new email records moves your email to the new
            provider. Mail sent to the old mailboxes will stop arriving there.
          </p>
        </>
      ) : null}
    </div>
  );
}
