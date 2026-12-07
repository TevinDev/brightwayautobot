"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ApiError,
  api,
  changeWebsiteLook,
  createWebsite,
  fetchAssetObjectUrl,
  getBusinessDetails,
  getMe,
  getBilling,
  getPlans,
  getWebsite,
  listTemplatePreviews,
  startTrial,
  moveSection,
  publishWebsite,
  saveSection,
  unpublishWebsite,
  type BusinessDetails,
  type SectionView,
  type SiteView,
  type TemplatePreview,
} from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { readPlanChoice } from "@/lib/plan-choice";
import SiteRenderer from "@/components/site/SiteRenderer";
import TemplateChooser from "@/components/site/TemplateChooser";
import SectionEditor, { SECTION_LABELS } from "@/components/editor/SectionEditor";
import DetailsPanel from "@/components/editor/DetailsPanel";
import AddressPanel from "@/components/editor/AddressPanel";
import AiSiteDraft from "@/components/editor/AiSiteDraft";
import { Alert, Button, Card, Loading, PageHeader, StatusBadge } from "@/components/ui";
import { Icon, type IconName } from "@/components/icons";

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
  const [previews, setPreviews] = useState<TemplatePreview[]>([]);
  const [category, setCategory] = useState("");

  const [tab, setTab] = useState<Tab>("sections");
  const [selected, setSelected] = useState<string | null>(null);
  const [view, setView] = useState<"phone" | "desktop">("phone");
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirmPublish, setConfirmPublish] = useState(false);
  // Set when publishing was refused because there is no plan yet: offers the free trial right here.
  const [planOffer, setPlanOffer] = useState<{ trialAvailable: boolean; trialDays: number; code: string; name: string } | null>(null);
  const [changingLook, setChangingLook] = useState(false);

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
      const biz = pickBusiness(me.businesses);
      if (!biz) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(biz.id);
      setCategory(biz.category);
      const [existing, info] = await Promise.all([getWebsite(biz.id), getBusinessDetails(biz.id)]);
      setDetails(info);
      // Only a website that doesn't exist yet needs the list of looks to choose from.
      if (!existing) setPreviews(await listTemplatePreviews(biz.id));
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

  async function openChangeLook() {
    if (!businessId) return;
    setError(null);
    try {
      setPreviews(await listTemplatePreviews(businessId)); // fresh, so locked and current are right
      setChangingLook(true);
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't load the looks.");
    }
  }

  async function changeLook(code: string) {
    if (!businessId) return;
    setBusy(true);
    setError(null);
    try {
      const updated = await changeWebsiteLook(businessId, code);
      setSite(updated);
      setSelected(updated.pages[0]?.sections[0]?.id ?? null);
      setChangingLook(false);
      setNotice("Your look has changed. Your words and pictures came with you. Publish when you're happy.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't change your look.");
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
      await afterPublish();
    } catch (e) {
      if (e instanceof ApiError && e.code === "PLAN_REQUIRED") {
        await offerPlan();
        return;
      }
      setError(e instanceof Error ? e.message : "We couldn't publish your website.");
    } finally {
      setBusy(false);
    }
  }

  async function afterPublish() {
    if (!businessId) return;
    setSite(await getWebsite(businessId));
    setConfirmPublish(false);
    setPlanOffer(null);
    setNotice("Your website is live! Share the link with your customers.");
    await api("/api/v1/onboarding/step/edit", { method: "PUT", body: JSON.stringify({ published: true }) }).catch(() => {});
  }

  /**
   * Publishing needs a plan. Instead of a dead-end error, suggest the plan they picked on the pricing page,
   * never one below the plan their chosen look needs, and fall back to the most popular plan.
   */
  async function offerPlan() {
    if (!businessId) return;
    try {
      const [billing, catalogue] = await Promise.all([getBilling(businessId), getPlans()]);
      const available = catalogue.plans.filter((p) => p.available);
      const needed = available.find((p) => p.name.toLowerCase() === site?.design?.requiredPlan?.toLowerCase());
      const picked = available.find((p) => p.code === readPlanChoice());
      const plan =
        (picked && (!needed || picked.priceCents >= needed.priceCents) ? picked : undefined) ??
        needed ??
        available.find((p) => p.code === "BUSINESS") ??
        available[0];
      if (!plan) throw new Error("no plan");
      setPlanOffer({ trialAvailable: billing.trialAvailable, trialDays: catalogue.trialDays, code: plan.code, name: plan.name });
    } catch {
      setError("Choose a plan to put your website online.");
    }
  }

  async function trialAndPublish() {
    if (!businessId || !planOffer) return;
    setBusy(true);
    setError(null);
    try {
      await startTrial(businessId, planOffer.code);
      await publishWebsite(businessId);
      await afterPublish();
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't start your free trial.");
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
    return (
      <div className="app-page app-page-narrow">
        <Alert kind="error">{error}</Alert>
      </div>
    );
  }
  if (site === undefined || !businessId) {
    return <Loading label="Loading your website…" />;
  }

  if (site === null) {
    return (
      <div className="app-page app-page-wide">
        <PageHeader
          eyebrow="Website"
          title="Choose how your website looks"
          subtitle="Each look below is filled in with your own name, details, logo and colours. Tap one to see it full size."
        />
        <p className="choose-note">
          Pick the look that suits you best. You can switch to another look later and keep your words and pictures.
          Some looks are part of higher plans and are marked with the plan they come with.
        </p>
        {error ? <Alert kind="error">{error}</Alert> : null}
        <TemplateChooser businessId={businessId} category={category} previews={previews} busy={busy}
          onChoose={chooseTemplate} />
      </div>
    );
  }

  const sections = site.pages[0]?.sections ?? [];
  const selectedSection = previewSite?.pages[0]?.sections.find((s) => s.id === selected) ?? null;
  const live = site.status === "PUBLISHED";
  const pillText = { saved: "All changes saved", pending: "Saving soon…", saving: "Saving…", error: "Couldn't save yet" }[saveState];

  const address = `${site.subdomain}.brightwaydigital.co.za`;
  const TABS: [Tab, string, IconName][] = [
    ["sections", "Make it yours", "layers"],
    ["details", "My details", "user"],
    ["address", "My domain", "globe"],
  ];

  return (
    <div className="app-page app-page-wide editor-page">
      <header className="editor-bar">
        <div className="editor-bar-main">
          <span className="page-eyebrow">Website</span>
          <div className="editor-bar-title">
            <h1 className="page-title">My website</h1>
            <StatusBadge tone={live ? "ok" : "neutral"}>{live ? "Live" : "Not published yet"}</StatusBadge>
          </div>
          <p className="editor-bar-meta">
            {live ? (
              <Link href={`/site/${site.subdomain}`} target="_blank" className="editor-bar-link">
                {address} <Icon name="external" size={15} />
              </Link>
            ) : (
              <span>{address}</span>
            )}
            <span aria-hidden="true">·</span>
            <span>{site.template.name} look</span>
          </p>
        </div>
        <div className="editor-bar-actions">
          <span className={`save-state save-${saveState}`} aria-live="polite">
            <span className="save-dot" aria-hidden="true" />
            {pillText}
          </span>
          <Button variant="secondary" onClick={openChangeLook} disabled={busy}>Change look</Button>
          <Button onClick={() => setConfirmPublish(true)} disabled={busy}>
            {live ? "Publish my changes" : "Publish my website"}
          </Button>
        </div>
        {live ? (
          <div className="editor-bar-strip">
            <span>
              {site.hasUnpublishedChanges
                ? "You have changes that visitors can't see yet. Publish them when you're ready."
                : "Visitors see the latest version of your website."}
            </span>
            <button type="button" className="link-button editor-offline" onClick={takeOffline} disabled={busy}>
              Take it offline
            </button>
          </div>
        ) : null}
      </header>

      {error ? <Alert kind="error">{error}</Alert> : null}
      {notice ? <Alert kind="success">{notice}</Alert> : null}

      {site.design && !site.design.allowed ? (
        <Alert kind="error">
          Your plan doesn&apos;t include the {site.template.name} look (it&apos;s part of the {site.design.requiredPlan} plan
          and above). {live ? "Your website stays online as it is, but you can't publish new changes until " : "You can't publish until "}
          you switch to a look in your plan or <Link href="/billing">upgrade your plan</Link>.{" "}
          <button type="button" className="btn btn-ghost" onClick={openChangeLook}>Change look</button>
        </Alert>
      ) : null}

      {confirmPublish && planOffer ? (
        <section className="publish-confirm" aria-labelledby="publish-title">
          <span className="publish-icon"><Icon name="website" size={22} /></span>
          <div className="publish-text">
            <h2 id="publish-title">
              {planOffer.trialAvailable ? `Go live free for ${planOffer.trialDays} days` : "Choose a plan to go live"}
            </h2>
            <p>
              {planOffer.trialAvailable
                ? `Your website is ready. Start a free trial of the ${planOffer.name} plan and it goes live at ${address} straight away. No card needed. You can change plan any time.`
                : `Your website is ready. Choose a plan and it goes live at ${address}.`}
            </p>
          </div>
          <div className="publish-actions">
            {planOffer.trialAvailable ? (
              <>
                <Link className="btn btn-secondary" href="/billing">Compare plans</Link>
                <Button onClick={trialAndPublish} disabled={busy}>{busy ? "Going live…" : "Start free trial and publish"}</Button>
              </>
            ) : (
              <>
                <Button variant="secondary" onClick={() => { setConfirmPublish(false); setPlanOffer(null); }}>Not yet</Button>
                <Link className="btn btn-primary" href="/billing">Choose a plan</Link>
              </>
            )}
          </div>
        </section>
      ) : confirmPublish ? (
        <section className="publish-confirm" aria-labelledby="publish-title">
          <span className="publish-icon"><Icon name="website" size={22} /></span>
          <div className="publish-text">
            <h2 id="publish-title">Ready to {live ? "publish your changes" : "go live"}?</h2>
            <p>
              Visitors will see your website at <strong>{address}</strong>. You can keep editing afterwards and publish
              again whenever you like.
            </p>
          </div>
          <div className="publish-actions">
            <Button variant="secondary" onClick={() => setConfirmPublish(false)}>Not yet</Button>
            <Button onClick={publish} disabled={busy}>{busy ? "Publishing…" : "Yes, publish"}</Button>
          </div>
        </section>
      ) : null}

      {changingLook ? (
        <section className="panel look-panel">
          <div className="panel-head">
            <h2 className="panel-title">Change your look</h2>
            <Button variant="ghost" onClick={() => setChangingLook(false)}>Close</Button>
          </div>
          <p className="panel-text">
            Your words, pictures and colours come with you. Parts the new look doesn&apos;t have are hidden, not deleted,
            so switching back brings them back.
          </p>
          <TemplateChooser businessId={businessId} category={category} previews={previews} busy={busy}
            mode="change" onChoose={changeLook} />
        </section>
      ) : null}

      <div className="editor-layout">
        <div className="editor-side">
          <div className="segmented" role="tablist" aria-label="What to change">
            {TABS.map(([key, label, icon]) => (
              <button key={key} type="button" role="tab" aria-selected={tab === key}
                className={tab === key ? "active" : ""} onClick={() => setTab(key)}>
                <Icon name={icon} size={17} />
                <span>{label}</span>
              </button>
            ))}
          </div>

          {tab === "sections" && businessId ? (
            <AiSiteDraft
              businessId={businessId}
              sections={sections}
              defaultOpen={!live}
              onApplied={(saved) => {
                // The saved words replace any older unsaved edits to the same parts.
                for (const s of saved) {
                  clearTimeout(timers.current[s.id]);
                  delete timers.current[s.id];
                  localStorage.removeItem(backupKey(s.id));
                }
                const ids = new Set(saved.map((s) => s.id));
                setDrafts((d) => Object.fromEntries(Object.entries(d).filter(([k]) => !ids.has(k))));
                setSectionErrors((e) => Object.fromEntries(Object.entries(e).filter(([k]) => !ids.has(k))));
                setSite((cur) =>
                  cur
                    ? {
                        ...cur,
                        hasUnpublishedChanges: true,
                        pages: cur.pages.map((p) => ({
                          ...p,
                          sections: p.sections.map((x) => saved.find((s) => s.id === x.id) ?? x),
                        })),
                      }
                    : cur,
                );
                setNotice("Your new words are in. Have a look, change anything you like, then publish.");
              }}
            />
          ) : null}

          {tab === "sections" && (
            <section className="panel sections-panel" aria-labelledby="sections-title">
              <div className="panel-head">
                <h2 className="panel-title" id="sections-title">Parts of your page</h2>
                <span className="panel-meta">{sections.length} parts</span>
              </div>
              <p className="panel-text">
                Open a part to change its words and pictures. Changes save by themselves.
                Want other colours? <Link href="/brand">Change my colours and logo</Link>.
              </p>
              <ol className="sec-list">
                {sections.map((s, i) => {
                  const label = SECTION_LABELS[s.type] ?? s.type;
                  const open = selected === s.id;
                  return (
                    <li key={s.id} className={`sec-item ${open ? "open" : ""} ${s.visible ? "" : "hidden-part"} ${sectionErrors[s.id] ? "has-error" : ""}`}>
                      <div className="sec-row" id={`section-${s.id}`}>
                        <button
                          type="button"
                          className="sec-toggle"
                          aria-expanded={open}
                          onClick={() => setSelected(open ? null : s.id)}
                        >
                          <span className="sec-num" aria-hidden="true">{i + 1}</span>
                          <span className="sec-label">
                            <strong>{label}</strong>
                            {!s.visible ? <small>Hidden from your website</small> : sectionErrors[s.id] ? <small className="sec-error">Needs a fix</small> : null}
                          </span>
                          <span className="sec-open" aria-hidden="true">{open ? "Done" : "Edit"}</span>
                        </button>
                        <div className="sec-tools">
                          <button type="button" className="icon-btn" aria-label={`Move ${label} up`} disabled={i === 0} onClick={() => move(s.id, "UP")}>
                            <Icon name="up" size={17} />
                          </button>
                          <button type="button" className="icon-btn" aria-label={`Move ${label} down`} disabled={i === sections.length - 1} onClick={() => move(s.id, "DOWN")}>
                            <Icon name="down" size={17} />
                          </button>
                          <button type="button" className="icon-btn" aria-label={s.visible ? `Hide ${label}` : `Show ${label}`} aria-pressed={!s.visible} onClick={() => toggleVisible(s)}>
                            <Icon name={s.visible ? "eye" : "eyeOff"} size={17} />
                          </button>
                        </div>
                      </div>
                      {open && selectedSection && selectedSection.id === s.id ? (
                        <div className="sec-body">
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
                    </li>
                  );
                })}
              </ol>
            </section>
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

        <div className="editor-preview">
          <div className="editor-preview-head">
            <span className="editor-preview-title">Preview</span>
            <div className="segmented segmented-sm" role="group" aria-label="Preview size">
              <button type="button" aria-pressed={view === "phone"} className={view === "phone" ? "active" : ""} onClick={() => setView("phone")}>
                <Icon name="phone" size={16} /> <span>Phone</span>
              </button>
              <button type="button" aria-pressed={view === "desktop"} className={view === "desktop" ? "active" : ""} onClick={() => setView("desktop")}>
                <Icon name="desktop" size={16} /> <span>Computer</span>
              </button>
            </div>
          </div>
          {view === "phone" ? (
            <div className="device-phone">
              <span className="device-notch" aria-hidden="true" />
              <div className="device-screen">
                {previewSite ? <SiteRenderer site={previewSite} imageUrl={imageUrl} mode="edit" /> : null}
              </div>
            </div>
          ) : (
            <div className="device-browser">
              <div className="dash-browser-bar" aria-hidden="true">
                <i /><i /><i />
                <span>{address}</span>
              </div>
              <div className="device-screen device-screen-wide">
                {previewSite ? <SiteRenderer site={previewSite} imageUrl={imageUrl} mode="edit" /> : null}
              </div>
            </div>
          )}
          <p className="editor-preview-note">This is how your website looks with your latest changes, before you publish.</p>
        </div>
      </div>
    </div>
  );
}
