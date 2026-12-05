"use client";
import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { refreshNotifications } from "@/lib/notifications";
import { ApiError, getEnquiries, getMe, setEnquiryStatus, type Enquiry } from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { Alert, Button, Card, Loading, PageHeader, StatusBadge } from "@/components/ui";

const FILTERS: { value: string; label: string }[] = [
  { value: "", label: "All" },
  { value: "NEW", label: "New" },
  { value: "READ", label: "Read" },
  { value: "REPLIED", label: "Replied" },
];

const LABEL: Record<Enquiry["status"], string> = { NEW: "New", READ: "Read", REPLIED: "Replied" };

function contactLink(contact: string): string | null {
  if (contact.includes("@")) return `mailto:${contact}`;
  const digits = contact.replace(/[^\d+]/g, "");
  return digits ? `tel:${digits}` : null;
}

export default function EnquiriesPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [items, setItems] = useState<Enquiry[]>([]);
  const [newCount, setNewCount] = useState(0);
  const [filter, setFilter] = useState("");
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [ready, setReady] = useState(false);

  const load = useCallback(async (id: string, status: string) => {
    const res = await getEnquiries(id, status || undefined);
    setItems(res.items);
    setNewCount(res.newCount);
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
      await load(biz.id, "");
      setReady(true);
    })().catch((e) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(e instanceof Error ? e.message : "We couldn't load your messages.");
    });
  }, [router, load]);

  async function changeFilter(value: string) {
    if (!businessId) return;
    setFilter(value);
    setError(null);
    try {
      await load(businessId, value);
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't load your messages.");
    }
  }

  async function mark(id: string, status: Enquiry["status"]) {
    if (!businessId) return;
    setBusy(id);
    setError(null);
    try {
      await setEnquiryStatus(businessId, id, status);
      await load(businessId, filter);
      refreshNotifications();
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't update that message. Please try again.");
    } finally {
      setBusy(null);
    }
  }

  if (!ready) {
    return error ? (
      <div className="app-page app-page-narrow">
        <Alert kind="error">{error}</Alert>
      </div>
    ) : (
      <Loading label="Loading your messages…" />
    );
  }

  return (
    <div className="app-page app-page-narrow">
      <PageHeader
        eyebrow="Messages"
        title="Messages from your website"
        subtitle={
          newCount > 0
            ? `You have ${newCount} new ${newCount === 1 ? "message" : "messages"}. Reply using the email or phone number they gave.`
            : "When someone fills in the form on your website, their message shows up here and we email you too."
        }
      />
      {error ? <Alert kind="error">{error}</Alert> : null}

      <div role="group" aria-label="Show messages" style={{ display: "flex", gap: 8, flexWrap: "wrap", marginBottom: 16 }}>
        {FILTERS.map((f) => (
          <Button
            key={f.value || "all"}
            type="button"
            size="md"
            variant={filter === f.value ? "primary" : "secondary"}
            aria-pressed={filter === f.value}
            onClick={() => changeFilter(f.value)}
          >
            {f.label}
          </Button>
        ))}
      </div>

      {items.length === 0 ? (
        <Card>
          <h3>No messages yet</h3>
          <p>
            Make sure your website is published. The “Send us a message” form appears in the contact part of your
            website, so share your website link and messages will arrive here.
          </p>
        </Card>
      ) : null}

      {items.map((m) => {
        const link = contactLink(m.contact);
        return (
          <Card key={m.id}>
            <div style={{ display: "flex", justifyContent: "space-between", gap: 12, flexWrap: "wrap" }}>
              <strong>{m.name}</strong>
              <StatusBadge tone={m.status === "NEW" ? "warn" : m.status === "REPLIED" ? "ok" : "neutral"}>
                {LABEL[m.status]}
              </StatusBadge>
            </div>
            <p style={{ margin: "4px 0" }}>
              {link ? <a href={link}>{m.contact}</a> : m.contact} ·{" "}
              {new Date(m.createdAt).toLocaleString("en-ZA", { dateStyle: "medium", timeStyle: "short" })}
            </p>
            {/* Plain text only: React escapes it, and line breaks are kept. */}
            <p style={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{m.message}</p>
            <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginTop: 12 }}>
              {m.status !== "READ" ? (
                <Button type="button" variant="secondary" disabled={busy === m.id} onClick={() => mark(m.id, "READ")}>
                  Mark as read
                </Button>
              ) : null}
              {m.status !== "REPLIED" ? (
                <Button type="button" variant="secondary" disabled={busy === m.id} onClick={() => mark(m.id, "REPLIED")}>
                  I have replied
                </Button>
              ) : null}
              {m.status !== "NEW" ? (
                <Button type="button" variant="ghost" disabled={busy === m.id} onClick={() => mark(m.id, "NEW")}>
                  Mark as new
                </Button>
              ) : null}
            </div>
          </Card>
        );
      })}
    </div>
  );
}
