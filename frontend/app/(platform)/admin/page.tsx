"use client";
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  ApiError,
  adminAudit,
  adminCustomers,
  adminFlags,
  adminMe,
  adminConfirmPayment,
  adminPayments,
  adminReinstate,
  adminSetFlag,
  adminSupportQueue,
  adminSupportReply,
  adminSupportRequest,
  adminSupportStatus,
  adminSuspend,
  adminVerifyAudit,
  type AdminAuditRow,
  type AdminCustomer,
  type AdminFlag,
  type AdminPayment,
  type StaffRole,
  type SupportRequest,
  type SupportStatus,
} from "@/lib/api";
import { STATUS_LABEL, SupportThread, statusTone } from "@/components/SupportThread";
import AdminOverview from "@/components/admin/AdminOverview";
import { Alert, Button, Card, Field, Loading, PageHeader, StatusBadge } from "@/components/ui";

type Tab = "overview" | "customers" | "support" | "payments" | "settings" | "audit";

const TABS: { id: Tab; label: string; roles: StaffRole[] }[] = [
  { id: "overview", label: "Overview", roles: ["ADMIN", "SUPPORT", "FINANCE"] },
  { id: "customers", label: "Customers", roles: ["ADMIN", "SUPPORT"] },
  { id: "support", label: "Support", roles: ["ADMIN", "SUPPORT"] },
  { id: "payments", label: "Payments", roles: ["ADMIN", "FINANCE"] },
  { id: "settings", label: "Settings", roles: ["ADMIN"] },
  { id: "audit", label: "Audit log", roles: ["ADMIN"] },
];

const rands = (cents: number) => `R${(cents / 100).toFixed(2)}`;
const when = (iso: string) => new Date(iso).toLocaleString("en-ZA", { dateStyle: "medium", timeStyle: "short" });

function Support() {
  const [filter, setFilter] = useState<SupportStatus | "">("OPEN");
  const [items, setItems] = useState<SupportRequest[] | null>(null);
  const [openCount, setOpenCount] = useState(0);
  const [selected, setSelected] = useState<SupportRequest | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async (status: string) => {
    setError(null);
    try {
      const q = await adminSupportQueue(status);
      setItems(q.items);
      setOpenCount(q.openCount);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not load support requests.");
    }
  }, []);

  useEffect(() => {
    load(filter);
  }, [filter, load]);

  async function open(id: string) {
    setError(null);
    try {
      setSelected(await adminSupportRequest(id));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not open that request.");
    }
  }

  async function setStatus(status: SupportStatus) {
    if (!selected) return;
    setError(null);
    try {
      setSelected(await adminSupportStatus(selected.id, status));
      await load(filter);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not change the status.");
    }
  }

  if (selected) {
    return (
      <>
        <Button type="button" variant="secondary" onClick={() => setSelected(null)}>Back to the list</Button>
        {error ? <Alert kind="error">{error}</Alert> : null}
        <SupportThread
          request={selected}
          me="staff"
          onReply={async (message) => {
            setSelected(await adminSupportReply(selected.id, message));
            await load(filter);
          }}
          actions={
            selected.status === "RESOLVED" ? (
              <Button type="button" variant="secondary" onClick={() => setStatus("OPEN")}>Reopen</Button>
            ) : (
              <Button type="button" variant="secondary" onClick={() => setStatus("RESOLVED")}>Mark resolved</Button>
            )
          }
        />
      </>
    );
  }

  return (
    <>
      <p className="panel-meta">{openCount} waiting for a reply. The AI assistant answers simple questions first; live chat is on Tawk.to.</p>
      <div style={{ display: "flex", gap: 8, margin: "8px 0 16px", flexWrap: "wrap" }}>
        {(["OPEN", "IN_PROGRESS", "RESOLVED", ""] as const).map((s) => (
          <Button key={s || "all"} type="button" variant={filter === s ? "primary" : "secondary"} onClick={() => setFilter(s)}>
            {s ? STATUS_LABEL[s] : "All"}
          </Button>
        ))}
      </div>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {!items ? <Loading label="Loading…" /> : items.length === 0 ? <p>No requests here.</p> : (
        <ul style={{ listStyle: "none", padding: 0, display: "grid", gap: 8 }}>
          {items.map((r) => (
            <li key={r.id}>
              <Card>
                <button type="button" onClick={() => open(r.id)} style={{ all: "unset", cursor: "pointer", display: "block", width: "100%" }}>
                  <strong>{r.subject}</strong>{" "}
                  <StatusBadge tone={statusTone(r.status)}>{STATUS_LABEL[r.status]}</StatusBadge>
                  <div className="panel-meta">
                    {r.businessName} · {r.customerEmail} · {when(r.updatedAt)}
                  </div>
                </button>
              </Card>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

function Customers() {
  const [q, setQ] = useState("");
  const [rows, setRows] = useState<AdminCustomer[] | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const search = useCallback(async (term: string) => {
    setError(null);
    try {
      setRows(await adminCustomers(term));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Search failed.");
    }
  }, []);

  useEffect(() => {
    search("");
  }, [search]);

  async function pause(c: AdminCustomer) {
    if (!c.businessId) return;
    const reason = window.prompt(`Why are you pausing ${c.businessName}? The reason is saved and emailed to the owner.`);
    if (!reason || !reason.trim()) return;
    setBusy(c.businessId);
    setError(null);
    try {
      await adminSuspend(c.businessId, reason.trim());
      await search(q);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not pause the website.");
    } finally {
      setBusy(null);
    }
  }

  async function restore(c: AdminCustomer) {
    if (!c.businessId) return;
    setBusy(c.businessId);
    setError(null);
    try {
      await adminReinstate(c.businessId);
      await search(q);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not switch the website back on.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <>
      <form
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          search(q);
        }}
        style={{ display: "flex", gap: 8, marginBottom: 16, flexWrap: "wrap" }}
      >
        <input
          className="field-input"
          style={{ flex: 1, minWidth: 220 }}
          value={q}
          onChange={(e) => setQ(e.target.value)}
          placeholder="Search by name, email, phone, business or website address"
          aria-label="Search customers"
        />
        <Button type="submit">Search</Button>
      </form>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {rows === null ? <Loading label="Searching…" /> : null}
      {rows?.length === 0 ? <Card><p>No customers match that search.</p></Card> : null}
      {rows?.map((c) => (
        <Card key={`${c.userId}-${c.businessId}`}>
          <div style={{ display: "flex", justifyContent: "space-between", gap: 12, flexWrap: "wrap" }}>
            <strong>{c.businessName ?? "No business yet"}</strong>
            <span style={{ display: "flex", gap: 6 }}>
              <StatusBadge tone={c.suspended ? "error" : c.websiteStatus === "PUBLISHED" ? "ok" : "neutral"}>
                {c.suspended ? "Paused" : c.websiteStatus === "PUBLISHED" ? "Live" : c.websiteStatus ? "Not published" : "No website"}
              </StatusBadge>
              {c.planStatus ? <StatusBadge tone={c.planStatus === "ACTIVE" ? "ok" : "warn"}>{c.planStatus}</StatusBadge> : null}
            </span>
          </div>
          <p style={{ margin: "4px 0" }}>
            {c.fullName} · {c.email}
            {c.phone ? ` · ${c.phone}` : ""} · joined {when(c.joinedAt)}
          </p>
          {c.subdomain ? <p>Address: {c.subdomain}</p> : null}
          {c.suspended && c.suspendedReason ? <p>Reason it was paused: {c.suspendedReason}</p> : null}
          {c.businessId && c.websiteStatus ? (
            <div style={{ marginTop: 8 }}>
              {c.suspended ? (
                <Button type="button" variant="secondary" disabled={busy === c.businessId} onClick={() => restore(c)}>
                  Switch website back on
                </Button>
              ) : (
                <Button type="button" variant="secondary" disabled={busy === c.businessId} onClick={() => pause(c)}>
                  Pause website
                </Button>
              )}
            </div>
          ) : null}
        </Card>
      ))}
    </>
  );
}

function Payments() {
  const [status, setStatus] = useState("");
  const [reference, setReference] = useState("");
  const [search, setSearch] = useState("");
  const [rows, setRows] = useState<AdminPayment[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(() => {
    setRows(null);
    setError(null);
    adminPayments(status, search).then(setRows).catch((e) => setError(e instanceof Error ? e.message : "Could not load payments."));
  }, [status, search]);
  useEffect(load, [load]);

  async function confirm(p: AdminPayment) {
    if (!window.confirm(`Mark ${rands(p.amountCents)} from ${p.businessName} (reference ${p.reference}) as received? ${p.purpose === "DOMAIN" ? "This registers their domain with real money from the reseller wallet." : "This switches their plan on."}`)) return;
    setError(null);
    try {
      await adminConfirmPayment(p.id);
      load();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not confirm that payment.");
    }
  }

  return (
    <>
      <div role="group" aria-label="Filter payments" style={{ display: "flex", gap: 8, marginBottom: 16, flexWrap: "wrap" }}>
        {["", "PENDING", "PAID", "FAILED", "REFUNDED"].map((s) => (
          <Button key={s || "all"} type="button" variant={status === s ? "primary" : "secondary"} onClick={() => setStatus(s)}>
            {s ? s.charAt(0) + s.slice(1).toLowerCase() : "All"}
          </Button>
        ))}
      </div>
      <form
        onSubmit={(e) => { e.preventDefault(); setSearch(reference); }}
        style={{ display: "flex", gap: 8, alignItems: "flex-end", flexWrap: "wrap", marginBottom: 16 }}
      >
        <div style={{ flex: "1 1 240px" }}>
          <Field
            id="payment-reference"
            label="Find by reference from the bank statement"
            placeholder="BW-K7M2QX9P"
            value={reference}
            onChange={(e) => setReference(e.target.value)}
          />
        </div>
        <Button type="submit" variant="secondary">Find</Button>
        {search ? <Button type="button" variant="ghost" onClick={() => { setReference(""); setSearch(""); }}>Clear</Button> : null}
      </form>
      <p className="field-help">
        Only mark a payment as received once the money shows in the bank account, for the exact amount, with this reference.
      </p>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {rows === null && !error ? <Loading label="Loading payments…" /> : null}
      {rows?.length === 0 ? <Card><p>{search ? `No payments with reference ${search}.` : "No payments yet."}</p></Card> : null}
      {rows?.map((p) => (
        <Card key={p.id}>
          <div style={{ display: "flex", justifyContent: "space-between", gap: 12, flexWrap: "wrap" }}>
            <strong>{rands(p.amountCents)} · {p.businessName}{p.customerEmail ? ` · ${p.customerEmail}` : ""}</strong>
            <StatusBadge tone={p.status === "PAID" ? "ok" : p.status === "FAILED" ? "error" : "warn"}>{p.status}</StatusBadge>
          </div>
          <p>
            {p.purpose} · {p.provider} ({p.method}) · {when(p.createdAt)}
            {p.paidAt ? ` · paid ${when(p.paidAt)}` : ""}
          </p>
          {p.reference ? <p>Reference: <strong>{p.reference}</strong></p> : null}
          {p.description ? <p>{p.description}</p> : null}
          {p.method === "MANUAL_EFT" && p.status === "PENDING" ? (
            <Button type="button" onClick={() => confirm(p)}>Mark as received</Button>
          ) : null}
          {p.failureReason ? <p>Failure: {p.failureReason}</p> : null}
        </Card>
      ))}
    </>
  );
}

function Settings() {
  const [flags, setFlags] = useState<AdminFlag[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(() => {
    adminFlags().then(setFlags).catch((e) => setError(e instanceof Error ? e.message : "Could not load settings."));
  }, []);
  useEffect(load, [load]);

  async function toggle(f: AdminFlag) {
    if (!window.confirm(`Turn "${f.key}" ${f.enabled ? "off" : "on"} for all customers?`)) return;
    setError(null);
    try {
      await adminSetFlag(f.key, !f.enabled);
      load();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not change that setting.");
    }
  }

  return (
    <>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {flags === null && !error ? <Loading label="Loading settings…" /> : null}
      {flags?.map((f) => (
        <Card key={f.key}>
          <div style={{ display: "flex", justifyContent: "space-between", gap: 12, flexWrap: "wrap", alignItems: "center" }}>
            <div>
              <strong>{f.key}</strong>
              <p>{f.description}</p>
            </div>
            <Button type="button" variant={f.enabled ? "primary" : "secondary"} aria-pressed={f.enabled} onClick={() => toggle(f)}>
              {f.enabled ? "On" : "Off"}
            </Button>
          </div>
        </Card>
      ))}
    </>
  );
}

function Audit() {
  const [rows, setRows] = useState<AdminAuditRow[] | null>(null);
  const [check, setCheck] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    adminAudit(100).then(setRows).catch((e) => setError(e instanceof Error ? e.message : "Could not load the audit log."));
  }, []);

  async function verify() {
    setCheck(null);
    try {
      const v = await adminVerifyAudit();
      setCheck(
        v.intact
          ? `The log is intact (${v.rowsChecked} entries checked).`
          : `The log has been tampered with. The first bad entry is number ${v.firstBrokenSeq}.`,
      );
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not check the log.");
    }
  }

  return (
    <>
      <div style={{ marginBottom: 16 }}>
        <Button type="button" variant="secondary" onClick={verify}>Check the log has not been changed</Button>
      </div>
      {check ? <Alert kind={check.startsWith("The log is intact") ? "success" : "error"}>{check}</Alert> : null}
      {error ? <Alert kind="error">{error}</Alert> : null}
      {rows === null && !error ? <Loading label="Loading…" /> : null}
      {rows?.length === 0 ? <Card><p>Nothing has been logged yet.</p></Card> : null}
      {rows?.map((r) => (
        <Card key={r.seq}>
          <strong>{r.action}</strong>
          <p>
            {r.actorEmail ?? "system"} ({r.actorRole ?? "-"}) · {when(r.createdAt)}
            {r.targetType ? ` · ${r.targetType} ${r.targetId ?? ""}` : ""}
          </p>
          {r.detail && r.detail !== "{}" ? <p style={{ overflowWrap: "anywhere" }}><code>{r.detail}</code></p> : null}
        </Card>
      ))}
    </>
  );
}

export default function AdminPage() {
  const router = useRouter();
  const [role, setRole] = useState<StaffRole | null>(null);
  const [tab, setTab] = useState<Tab | null>(null);
  const [denied, setDenied] = useState(false);

  useEffect(() => {
    adminMe()
      .then((me) => {
        setRole(me.role);
        setTab(TABS.find((t) => t.roles.includes(me.role))?.id ?? null);
      })
      .catch((e) => {
        if (e instanceof ApiError && e.status === 401) router.push("/login");
        else setDenied(true);
      });
  }, [router]);

  if (denied) {
    return (
      <div className="app-page app-page-narrow">
        <Alert kind="error">This page is for the Brightway team.</Alert>
      </div>
    );
  }
  if (!role || !tab) return <Loading label="Loading…" />;

  const visible = TABS.filter((t) => t.roles.includes(role));
  return (
    <div className="app-page">
      <PageHeader eyebrow="Brightway team" title="Admin" subtitle={`Signed in as ${role.toLowerCase()}.`} />
      <div role="tablist" aria-label="Admin sections" style={{ display: "flex", gap: 8, marginBottom: 16, flexWrap: "wrap" }}>
        {visible.map((t) => (
          <Button
            key={t.id}
            type="button"
            role="tab"
            aria-selected={tab === t.id}
            variant={tab === t.id ? "primary" : "secondary"}
            onClick={() => setTab(t.id)}
          >
            {t.label}
          </Button>
        ))}
      </div>
      {tab === "overview" ? <AdminOverview go={(t) => setTab(t)} /> : null}
      {tab === "customers" ? <Customers /> : null}
      {tab === "support" ? <Support /> : null}
      {tab === "payments" ? <Payments /> : null}
      {tab === "settings" ? <Settings /> : null}
      {tab === "audit" ? <Audit /> : null}
    </div>
  );
}
