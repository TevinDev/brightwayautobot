"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ApiError,
  api,
  createWebsite,
  fetchAssetObjectUrl,
  getBusinessDetails,
  getMe,
  getWebsite,
  listTemplates,
  moveSection,
  publishWebsite,
  saveSection,
  unpublishWebsite,
  type BusinessDetails,
  type SectionView,
  type SiteView,
  type TemplateInfo,
} from "@/lib/api";
import SiteRenderer from "@/components/site/SiteRenderer";
import SectionEditor, { SECTION_LABELS } from "@/components/editor/SectionEditor";
import DetailsPanel from "@/components/editor/DetailsPanel";
import AddressPanel from "@/components/editor/AddressPanel";
import { Alert, Button, Card } from "@/components/ui";

type Tab = "sections" | "details" | "address";
type SaveState = "saved" | "pending" | "saving" | "error";

const AUTOSAVE_MS = 1200;
const backupKey = (sectionId: string) => `bw-draft:${sectionId}`;

type Backup = { content: Record<string, unknown>; ts: number };

function omit<T>(obj: Record<string, T>, key: string): Record<string, T> {
  const copy = { ...obj };
  delete copy[key];
  return copy;
}

function readBackup(sectionId: string): Backup | null {
  try {
    const raw = localStorage.getItem(backupKey(sectionId));
    return raw ? (JSON.parse(raw) as Backup) : null;
  } catch {
    return null;
  }
}

function referencedAssets(site: SiteView, drafts: Record<string, Record<string, unknown>>): string[] {
  const found = new Set<string>(site.assetIds);
  for (const page of site.pages) {
    for (const s of page.sections) {
      const c = drafts[s.id] ?? s.content;
      if (typeof c.imageAssetId === "string" && c.imageAssetId) found.add(c.imageAssetId);
      if (Array.isArray(c.imageAssetIds)) {
        c.imageAssetIds.forEach((id) => typeof id === "string" && found.add(id));
      }
    }
  }
  return Array.from(found);
}

export default function WebsiteEditorPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [site, setSite] = useState<SiteView | null | undefined>(undefined); // undefined = loading, null = none yet
  const [details, setDetails] = useState<BusinessDetails | null>(null);
  const [templates, setTemplates] = useState<TemplateInfo[]>([]);
  const [category, setCategory] = useState("");

  const [tab, setTab] = useState<Tab>("sections");
  const [selected, setSelected] = useState<string | null>(null);
  const [view, setView] = useState<"phone" | "desktop">("phone");
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirmPublish, setConfirmPublish] = useState(false);

  const [drafts, setDrafts] = useState<Record<string, Record<string, unknown>>>({});
  const [sectionErrors, setSectionErrors] = useState<Record<string, string>>({});
  const [saveState, setSaveState] = useState<SaveState>("saved");
  const [images, setImages] = useState<Record<string, string>>({});

  const draftsRef = useRef(drafts);
  draftsRef.current = drafts;
  const timers = useRef<Record<string, ReturnType<typeof setTimeout>>>({});
  const fetching = useRef<Set<string>>(new Set());

  // ---- initial load, including draft recovery ----
  useEffect(() => {
    (async () => {
      const me = await getMe();
      const biz = me.businesses[0];
      if (!biz) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(biz.id);
      setCategory(biz.category);
      const [existing, info, tpl] = await Promise.all([
        getWebsite(biz.id),
        getBusinessDetails(biz.id),
        listTemplates(),
      ]);
      setDetails(info);
      setTemplates(tpl);
      setSite(existing);
      if (existing) {
        setSelected(existing.pages[0]?.sections[0]?.id ?? null);
        const recovered: Record<string, Record<string, unknown>> = {};
        for (const s of existing.pages[0]?.sections ?? []) {
          const b = readBackup(s.id);
          if (b && b.ts > Date.parse(s.updatedAt)) recovered[s.id] = b.content;
          else if (b) localStorage.removeItem(backupKey(s.id));
        }
        if (Object.keys(recovered).length > 0) {
          setDrafts(recovered);
          setSaveState("pending");
          setNotice("We found changes you hadn't saved and brought them back. Saving them now.");
        }
      }
    })().catch((e) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(e instanceof Error ? e.message : "We couldn't load your website.");
    });
  }, [router]);

  // ---- picture loading (signed-in pictures need an authenticated fetch) ----
  useEffect(() => {
    if (!site || !businessId) return;
    for (const id of referencedAssets(site, drafts)) {
      if (images[id] || fetching.current.has(id)) continue;
      fetching.current.add(id);
      fetchAssetObjectUrl(businessId, id).then((url) => {
        if (url) setImages((m) => ({ ...m, [id]: url }));
      });
    }
  }, [site, drafts, businessId, images]);

  const imageUrl = useCallback((id: string) => images[id], [images]);

  // ---- autosave ----
  const flush = useCallback(
    async (sectionId: string) => {
      const content = draftsRef.current[sectionId];
      if (!content || !businessId) return;
      setSaveState("saving");
      try {
        const saved = await saveSection(businessId, sectionId, { content });
        setSectionErrors((e) => omit(e, sectionId));
        setSite((cur) =>
          cur
            ? {
                ...cur,
                hasUnpublishedChanges: true,
                pages: cur.pages.map((p) => ({
                  ...p,
                  sections: p.sections.map((s) => (s.id === sectionId ? { ...s, ...saved } : s)),
                })),
              }
            : cur,
        );
        setDrafts((d) => {
          if (d[sectionId] !== content) return d; // edited again while saving: keep the newer draft
          localStorage.removeItem(backupKey(sectionId));
          return omit(d, sectionId);
        });
        setSaveState(Object.keys(draftsRef.current).some((k) => k !== sectionId) ? "pending" : "saved");
      } catch (e) {
        if (e instanceof ApiError && e.status === 400) {
          // a rule was broken (for example an empty heading): keep the draft and explain
          setSectionErrors((m) => ({ ...m, [sectionId]: e.message }));
          setSaveState("error");
        } else {
          setSaveState("error");
          timers.current[sectionId] = setTimeout(() => flush(sectionId), 5000);
        }
      }
    },
    [businessId],
  );

  // recovered drafts need a save kick-off once the business id is known
  useEffect(() => {
    if (!businessId) return;
    Object.keys(draftsRef.current).forEach((id) => {
      if (!timers.current[id]) timers.current[id] = setTimeout(() => flush(id), 500);
    });
  }, [businessId, site, flush]);

  function editSection(sectionId: string, content: Record<string, unknown>) {
    setDrafts((d) => ({ ...d, [sectionId]: content }));
    try {
      localStorage.setItem(backupKey(sectionId), JSON.stringify({ content, ts: Date.now() } satisfies Backup));
    } catch {
      /* storage full or blocked: autosave still works */
    }
    setSaveState("pending");
    clearTimeout(timers.current[sectionId]);
    timers.current[sectionId] = setTimeout(() => flush(sectionId), AUTOSAVE_MS);
  }

  async function flushAll() {
    Object.values(timers.current).forEach(clearTimeout);
    timers.current = {};
    await Promise.all(Object.keys(draftsRef.current).map((id) => flush(id)));
  }

  // warn before leaving with unsaved edits
  useEffect(() => {
    const handler = (e: BeforeUnloadEvent) => {
      if (Object.keys(draftsRef.current).length > 0) e.preventDefault();
    };
    window.addEventListener("beforeunload", handler);
    return () => window.removeEventListener("beforeunload", handler);
  }, []);

  // ---- actions ----
  async function chooseTemplate(code: string) {
    if (!businessId) return;
    setBusy(true);
    setError(null);
    try {
      const created = await createWebsite(businessId, code);
      setSite(created);
      setSelected(created.pages[0]?.sections[0]?.id ?? null);
      await api("/api/v1/onboarding/step/template", { method: "PUT", body: JSON.stringify({ template: code }) }).catch(() => {});
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't create your website.");
    } finally {
      setBusy(false);
    }
  }

  async function toggleVisible(section: SectionView) {
    if (!businessId) return;
    try {
      const saved = await saveSection(businessId, section.id, { visible: !section.visible });
      setSite((cur) =>
        cur
          ? {
              ...cur,
              hasUnpublishedChanges: true,
              pages: cur.pages.map((p) => ({
                ...p,
                sections: p.sections.map((s) => (s.id === section.id ? { ...s, visible: saved.visible } : s)),
              })),
            }
          : cur,
      );
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't change that.");
    }
  }

  async function move(sectionId: string, direction: "UP" | "DOWN") {
    if (!businessId) return;
    try {
      const updated = await moveSection(businessId, sectionId, direction);
      setSite((cur) => (cur ? { ...cur, pages: updated.pages, hasUnpublishedChanges: true } : cur));
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't move that.");
    }
  }

  async function publish() {
    if (!businessId) return;
    setBusy(true);
    setError(null);
    try {
      await flushAll();
      if (Object.keys(draftsRef.current).length > 0) {
        setError("Please fix the highlighted problem before you publish.");
        return;
      }
      await publishWebsite(businessId);
      setSite(await getWebsite(businessId));
      setConfirmPublish(false);
      setNotice("Your website is live! Share the link with your customers.");
      await api("/api/v1/onboarding/step/edit", { method: "PUT", body: JSON.stringify({ published: true }) }).catch(() => {});
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't publish your website.");
    } finally {
      setBusy(false);
    }
  }

  async function takeOffline() {
    if (!businessId) return;
    setBusy(true);
    try {
      setSite(await unpublishWebsite(businessId));
      setNotice("Your website is offline. Your changes are safe and you can publish again any time.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't take your website offline.");
    } finally {
      setBusy(false);
    }
  }

  // ---- derived preview: server state + unsaved edits + latest business details ----
  const previewSite: SiteView | null = useMemo(() => {
    if (!site) return null;
    return {
      ...site,
      business: details
        ? {
            ...site.business,
            name: details.name,
            description: details.description,
            phone: details.phoneNumber,
            whatsapp: details.whatsappNumber,
            email: details.email,
            areaServed: details.areaServed,
            openingHours: details.openingHours,
          }
        : site.business,
      pages: site.pages.map((p) => ({
        ...p,
        sections: p.sections.map((s) => (drafts[s.id] ? { ...s, content: drafts[s.id] } : s)),
      })),
    };
  }, [site, details, drafts]);

  // ---- render ----
  if (error && site === undefined) {
    return <div className="container-narrow"><Alert kind="error">{error}</Alert></div>;
  }
  if (site === undefined || !businessId) {
    return <div className="container-narrow"><Card>Loading your website…</Card></div>;
  }

  if (site === null) {
    const suggested = templates.filter((t) => t.categories.includes(category));
    const others = templates.filter((t) => !t.categories.includes(category));
    return (
      <div className="container">
        <h1 style={{ fontSize: "1.5rem" }}>Choose how your website looks</h1>
        <p style={{ color: "var(--ink-soft)" }}>
          We fill it in with your business details, logo and colours. You can change everything afterwards.
        </p>
        {error ? <Alert kind="error">{error}</Alert> : null}
        {[...suggested, ...others].map((t) => (
          <div className="card" key={t.code} style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12, flexWrap: "wrap" }}>
            <div>
              <h3 style={{ margin: 0 }}>{t.name}</h3>
              {suggested.includes(t) ? <span className="save-pill">Recommended for your business</span> : null}
            </div>
            <Button onClick={() => chooseTemplate(t.code)} disabled={busy}>Use this look</Button>
          </div>
        ))}
      </div>
    );
  }

  const sections = site.pages[0]?.sections ?? [];
  const selectedSection = previewSite?.pages[0]?.sections.find((s) => s.id === selected) ?? null;
  const live = site.status === "PUBLISHED";
  const pillText = { saved: "All changes saved", pending: "Saving soon…", saving: "Saving…", error: "Couldn't save yet" }[saveState];

  return (
    <div className="container" style={{ maxWidth: 1200 }}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12, flexWrap: "wrap" }}>
        <h1 style={{ fontSize: "1.5rem", margin: "8px 0" }}>My website</h1>
        <div style={{ display: "flex", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
          <span className={`save-pill ${saveState === "error" ? "error" : ""}`} aria-live="polite">{pillText}</span>
          <Link href="/dashboard" className="btn btn-ghost" style={{ textDecoration: "none" }}>Back to dashboard</Link>
          <Button onClick={() => setConfirmPublish(true)} disabled={busy}>
            {live ? "Publish my changes" : "Publish my website"}
          </Button>
        </div>
      </div>

      {error ? <Alert kind="error">{error}</Alert> : null}
      {notice ? <Alert kind="success">{notice}</Alert> : null}

      {live ? (
        <Alert kind="info">
          Your website is live.{" "}
          <Link href={`/site/${site.subdomain}`} target="_blank">View my website</Link>
          {site.hasUnpublishedChanges ? " You have changes that are not published yet." : ""}{" "}
          <button type="button" className="btn btn-ghost" onClick={takeOffline} disabled={busy}>Take it offline</button>
        </Alert>
      ) : null}

      {confirmPublish ? (
        <Card>
          <h3>Ready to {live ? "publish your changes" : "go live"}?</h3>
          <p>
            Visitors will see your website at <strong>{site.subdomain}.brightwaydigital.co.za</strong>.
            You can keep editing afterwards and publish again whenever you like.
          </p>
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
            <Button onClick={publish} disabled={busy}>{busy ? "Publishing…" : "Yes, publish"}</Button>
            <Button variant="secondary" onClick={() => setConfirmPublish(false)}>Not yet</Button>
          </div>
        </Card>
      ) : null}

      <div className="editor-layout">
        <div>
          <div className="tabs" role="tablist">
            {([["sections", "Make it yours"], ["details", "My details"], ["address", "My website address"]] as [Tab, string][]).map(([key, label]) => (
              <button key={key} role="tab" aria-selected={tab === key} className={`tab ${tab === key ? "active" : ""}`}
                onClick={() => setTab(key)}>{label}</button>
            ))}
          </div>

          {tab === "sections" && (
            <Card>
              <p style={{ marginTop: 0, color: "var(--ink-soft)" }}>
                Tap a part of your page to change it. Your changes save by themselves.
                Want other colours? <Link href="/brand">Change my colours and logo</Link>.
              </p>
              {sections.map((s, i) => (
                <div className="section-row" key={s.id}>
                  <div className="grow">
                    {SECTION_LABELS[s.type] ?? s.type}
                    {!s.visible ? <div className="muted">Hidden from your website</div> : null}
                  </div>
                  <Button variant="ghost" aria-label="Move up" disabled={i === 0} onClick={() => move(s.id, "UP")}>↑</Button>
                  <Button variant="ghost" aria-label="Move down" disabled={i === sections.length - 1} onClick={() => move(s.id, "DOWN")}>↓</Button>
                  <Button variant="ghost" onClick={() => toggleVisible(s)}>{s.visible ? "Hide" : "Show"}</Button>
                  <Button variant={selected === s.id ? "primary" : "secondary"} onClick={() => setSelected(s.id)}>Change</Button>
                </div>
              ))}
              {selectedSection ? (
                <div style={{ marginTop: 20 }}>
                  <SectionEditor
                    key={selectedSection.id}
                    section={selectedSection}
                    businessId={businessId}
                    imageUrl={imageUrl}
                    error={sectionErrors[selectedSection.id]}
                    onChange={(content) => editSection(selectedSection.id, content)}
                  />
                </div>
              ) : null}
            </Card>
          )}

          {tab === "details" && details ? (
            <Card>
              <DetailsPanel
                businessId={businessId}
                details={details}
                onSaved={(d) => {
                  setDetails(d);
                  setSite((cur) => (cur ? { ...cur, hasUnpublishedChanges: true } : cur));
                }}
              />
            </Card>
          ) : null}

          {tab === "address" && (
            <Card>
              <AddressPanel
                businessId={businessId}
                current={site.subdomain}
                onSaved={(subdomain) => setSite((cur) => (cur ? { ...cur, subdomain, hasUnpublishedChanges: true } : cur))}
              />
            </Card>
          )}
        </div>

        <div>
          <div className="tabs">
            <button className={`tab ${view === "phone" ? "active" : ""}`} onClick={() => setView("phone")}>On a phone</button>
            <button className={`tab ${view === "desktop" ? "active" : ""}`} onClick={() => setView("desktop")}>On a computer</button>
          </div>
          <div className={`preview-frame ${view === "phone" ? "mobile" : ""}`}>
            {previewSite ? <SiteRenderer site={previewSite} imageUrl={imageUrl} mode="edit" /> : null}
          </div>
        </div>
      </div>
    </div>
  );
}
