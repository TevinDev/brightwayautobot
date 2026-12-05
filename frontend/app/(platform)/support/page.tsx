"use client";
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  ApiError,
  errorMessage,
  getFaq,
  getMe,
  getSupportRequest,
  mySupportRequests,
  openSupportRequest,
  replyToSupportRequest,
  type FaqItem,
  type SupportRequest,
} from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { refreshNotifications } from "@/lib/notifications";
import { supportWhatsappUrl } from "@/lib/contact";
import { openLiveChat, liveChatConfigured } from "@/components/LiveChat";
import { STATUS_LABEL, SupportThread, statusTone, when } from "@/components/SupportThread";
import { Alert, Button, Card, Field, Loading, PageHeader, StatusBadge } from "@/components/ui";

const TOPICS = ["My website", "Logo and colours", "Domain", "Payments and my plan", "Shop", "Email", "Something else"];

export default function SupportPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [faq, setFaq] = useState<FaqItem[]>([]);
  const [items, setItems] = useState<SupportRequest[] | null>(null);
  const [open, setOpen] = useState<SupportRequest | null>(null);
  const [showForm, setShowForm] = useState(false);
  const [topic, setTopic] = useState(TOPICS[0]);
  const [subject, setSubject] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const whatsapp = supportWhatsappUrl();

  const load = useCallback(async () => {
    const [me, list] = await Promise.all([getMe(), mySupportRequests()]);
    setBusinessId(pickBusiness(me.businesses)?.id ?? null);
    setItems(list.items);
  }, []);

  useEffect(() => {
    load().catch((e: unknown) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(errorMessage(e));
    });
    getFaq().then(setFaq).catch(() => setFaq([]));
  }, [load, router]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!businessId) return;
    setBusy(true);
    setError(null);
    try {
      const created = await openSupportRequest(businessId, `${topic}: ${subject.trim()}`, message);
      setSubject("");
      setMessage("");
      setShowForm(false);
      setSent(true);
      setOpen(created);
      await load();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  async function view(id: string) {
    setError(null);
    setSent(false);
    try {
      setOpen(await getSupportRequest(id));
      refreshNotifications();
      setItems((rows) => rows?.map((r) => (r.id === id ? { ...r, unread: false } : r)) ?? rows);
    } catch (err) {
      setError(errorMessage(err));
    }
  }

  if (items === null && !error) return <Loading label="Loading support…" />;

  return (
    <div className="app-page">
      <PageHeader
        eyebrow="Help centre"
        title="Support"
        subtitle="Ask us anything about your website, domain, plan or payments. We usually reply within one working day."
        actions={
          <Button onClick={() => { setShowForm(true); setOpen(null); setSent(false); }}>New support request</Button>
        }
      />
      {error ? <Alert kind="error">{error}</Alert> : null}
      {sent ? <Alert kind="success">Thanks, we have your request. We will email you when we reply.</Alert> : null}

      <div className="support-channels">
        {liveChatConfigured() ? (
          <button type="button" className="support-channel" onClick={openLiveChat}>
            <strong>Live chat</strong>
            <span>Chat to us now, during office hours.</span>
          </button>
        ) : null}
        {whatsapp ? (
          <a className="support-channel" href={whatsapp} target="_blank" rel="noopener noreferrer">
            <strong>WhatsApp</strong>
            <span>Send us a message from your phone.</span>
          </a>
        ) : null}
        <button type="button" className="support-channel" onClick={() => { setShowForm(true); setOpen(null); }}>
          <strong>Support request</strong>
          <span>Best for anything that needs us to look into your account.</span>
        </button>
      </div>

      {showForm ? (
        <section className="panel" aria-label="New support request">
          <h2 className="panel-title">New support request</h2>
          <form onSubmit={submit} className="form-stack">
            <label className="field">
              <span className="field-label">What is it about?</span>
              <select className="field-input" value={topic} onChange={(e) => setTopic(e.target.value)}>
                {TOPICS.map((t) => <option key={t}>{t}</option>)}
              </select>
            </label>
            <Field
              id="support-subject"
              label="Short title"
              value={subject}
              maxLength={120}
              required
              onChange={(e) => setSubject(e.target.value)}
              placeholder="For example: My domain is not working"
            />
            <label className="field">
              <span className="field-label">How can we help?</span>
              <textarea
                className="field-input"
                value={message}
                maxLength={4000}
                required
                onChange={(e) => setMessage(e.target.value)}
                placeholder="Tell us what happened and what you expected. The more detail, the faster we can help."
              />
            </label>
            <div className="panel-actions">
              <Button type="submit" disabled={busy || !businessId}>{busy ? "Sending…" : "Send request"}</Button>
              <Button type="button" variant="secondary" onClick={() => setShowForm(false)}>Cancel</Button>
            </div>
          </form>
        </section>
      ) : null}

      {open ? (
        <section className="panel">
          <SupportThread
            request={open}
            me="customer"
            onReply={async (text) => {
              setOpen(await replyToSupportRequest(open.id, text));
              await load();
            }}
            actions={<Button type="button" variant="secondary" onClick={() => setOpen(null)}>Back to my requests</Button>}
          />
        </section>
      ) : null}

      <div className="dash-grid support-grid">
        <section className="panel">
          <div className="panel-head">
            <h2 className="panel-title">My support requests</h2>
          </div>
          {items && items.length > 0 ? (
            <ul className="list-rows">
              {items.map((r) => (
                <li key={r.id}>
                  <button type="button" className="ticket-row" onClick={() => view(r.id)}>
                    <strong className="truncate">
                      {r.unread ? <span className="unread-dot" aria-label="New reply" /> : null}
                      {r.subject}
                    </strong>
                    <span className="panel-meta">Updated {when(r.updatedAt)}</span>
                  </button>
                  <StatusBadge tone={statusTone(r.status)}>{STATUS_LABEL[r.status]}</StatusBadge>
                </li>
              ))}
            </ul>
          ) : (
            <p className="panel-text">You have not asked us anything yet.</p>
          )}
        </section>
        <section className="panel">
          <div className="panel-head">
            <h2 className="panel-title">Common questions</h2>
          </div>
          {faq.length === 0 ? (
            <p className="panel-text">No articles yet.</p>
          ) : (
            <div className="support-faq">
              {faq.map((f) => (
                <details key={f.question}>
                  <summary>{f.question}</summary>
                  <p>{f.answer}</p>
                </details>
              ))}
            </div>
          )}
        </section>
      </div>
      {items === null ? <Card><p>Could not load your requests.</p></Card> : null}
    </div>
  );
}
