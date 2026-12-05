"use client";

import { useEffect, useState } from "react";
import {
  getAiDraftStatus,
  requestAiDraft,
  saveSection,
  type AiDraft,
  type AiDraftStatus,
  type SectionView,
} from "@/lib/api";
import { Alert, Button } from "@/components/ui";
import { SECTION_LABELS } from "./SectionEditor";

type Props = {
  businessId: string;
  sections: SectionView[];
  /** Called with the sections that were saved, so the editor can refresh and drop stale edits. */
  onApplied: (saved: SectionView[]) => void;
  /** Start with the questions showing, for example while the website is still being built. */
  defaultOpen?: boolean;
};

const TONES: [string, string][] = [
  ["friendly", "Friendly"],
  ["professional", "Professional"],
  ["warm", "Warm and personal"],
  ["bold", "Bold and confident"],
  ["premium", "Refined and premium"],
];

type Item = { name?: string; title?: string; question?: string; answer?: string; description?: string; price?: string };

/** The plain text of one proposal, for the owner to read before choosing. */
function preview(content: Record<string, unknown>): { heading: string; lines: string[] } {
  const str = (k: string) => (typeof content[k] === "string" ? (content[k] as string) : "");
  const heading = str("headline") || str("title");
  const lines: string[] = [];
  for (const k of ["subheadline", "intro", "body", "note"]) if (str(k)) lines.push(str(k));
  const items = Array.isArray(content.items) ? (content.items as Item[]) : [];
  for (const it of items) {
    const head = it.name ?? it.title ?? it.question ?? "";
    const rest = it.description ?? it.answer ?? "";
    lines.push(rest ? `${head}: ${rest}` : head);
  }
  return { heading, lines };
}

/** Keeps what the AI must not know: prices the owner already typed stay with the matching service. */
function merge(section: SectionView, proposed: Record<string, unknown>): Record<string, unknown> {
  const next = { ...section.content, ...proposed };
  if (section.type === "SERVICES" && Array.isArray(proposed.items)) {
    const old = new Map<string, string>();
    for (const it of (section.content.items as Item[] | undefined) ?? []) {
      if (it.name && it.price) old.set(it.name.trim().toLowerCase(), it.price);
    }
    next.items = (proposed.items as Item[]).map((it) => {
      const price = it.name ? old.get(it.name.trim().toLowerCase()) : undefined;
      return price ? { ...it, price } : it;
    });
  }
  return next;
}

/**
 * Owner answers a few questions and the AI proposes the words for the website. Nothing is saved until the
 * owner ticks the parts they want and confirms. The server has already checked every proposal.
 */
export default function AiSiteDraft({ businessId, sections, onApplied, defaultOpen = false }: Props) {
  const [status, setStatus] = useState<AiDraftStatus | null>(null);
  const [open, setOpen] = useState(defaultOpen);
  const [prompt, setPrompt] = useState("");
  const [tone, setTone] = useState("friendly");
  const [services, setServices] = useState("");
  const [audience, setAudience] = useState("");
  const [different, setDifferent] = useState("");
  const [draft, setDraft] = useState<AiDraft | null>(null);
  const [chosen, setChosen] = useState<Record<string, boolean>>({});
  const [busy, setBusy] = useState<"write" | "apply" | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    getAiDraftStatus(businessId).then(setStatus).catch(() => setStatus(null));
  }, [businessId]);

  if (!status || !status.enabled) return null;
  const left = Math.max(0, status.monthlyLimit - status.usedThisMonth);

  async function write() {
    setBusy("write");
    setError(null);
    try {
      const list = services.split("\n").map((s) => s.trim()).filter(Boolean).slice(0, 8);
      const result = await requestAiDraft(businessId, { prompt, tone, services: list, audience, different });
      setDraft(result);
      setChosen(Object.fromEntries(result.sections.map((s) => [s.sectionId, true])));
      setStatus((s) => (s ? { ...s, usedThisMonth: s.monthlyLimit - result.remainingThisMonth } : s));
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't write your website right now.");
    } finally {
      setBusy(null);
    }
  }

  async function apply() {
    if (!draft) return;
    setBusy("apply");
    setError(null);
    const saved: SectionView[] = [];
    const failed: string[] = [];
    for (const p of draft.sections) {
      const section = sections.find((s) => s.id === p.sectionId);
      if (!chosen[p.sectionId] || !section) continue;
      try {
        saved.push(await saveSection(businessId, p.sectionId, { content: merge(section, p.content) }));
      } catch {
        failed.push(SECTION_LABELS[p.type] ?? p.type);
      }
    }
    if (saved.length > 0) onApplied(saved);
    if (failed.length > 0) {
      setError(`We couldn't save: ${failed.join(", ")}. The rest were saved.`);
    } else {
      setDraft(null);
      setOpen(false);
    }
    setBusy(null);
  }

  const picked = draft ? draft.sections.filter((s) => chosen[s.sectionId]).length : 0;

  return (
    <section className="ai-site">
      <div className="ai-logo-head">
        <span className="ai-logo-badge">AI</span>
        <div>
          <h2>Write my website for me</h2>
          <p>
            Answer a few questions and we&apos;ll write the words. You choose what to keep, and you can edit everything.
            {" "}
            {left} of {status.monthlyLimit} AI {status.monthlyLimit === 1 ? "draft" : "drafts"} left this month.
          </p>
        </div>
      </div>

      {!open ? (
        <Button onClick={() => setOpen(true)} disabled={left === 0}>
          {left === 0 ? "No drafts left this month" : "Get started"}
        </Button>
      ) : (
        <>
          <label className="field">
            <span className="field-label">Tell us about your business and what you want on your website</span>
            <textarea className="field-input" rows={4} maxLength={1000} value={prompt}
              placeholder="e.g. I run a small catering business in Soweto. We do weddings, funerals and office lunches. I want a warm website that makes people want to call me."
              onChange={(e) => setPrompt(e.target.value)} />
            <span className="field-help">The more you tell us, the better the words. You can add the details below too.</span>
          </label>
          <label className="field">
            <span className="field-label">How should it sound?</span>
            <select className="field-input" value={tone} onChange={(e) => setTone(e.target.value)}>
              {TONES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
            </select>
          </label>
          <label className="field">
            <span className="field-label">Your services, one per line (optional)</span>
            <textarea className="field-input" rows={4} maxLength={600} value={services}
              placeholder={"Wedding platters\nOffice lunches\nBirthday cakes"}
              onChange={(e) => setServices(e.target.value)} />
            <span className="field-help">We&apos;ll use your words for the names. Leave this empty and we&apos;ll suggest some.</span>
          </label>
          <label className="field">
            <span className="field-label">Who are your customers? (optional)</span>
            <input className="field-input" maxLength={300} value={audience}
              placeholder="e.g. families and small businesses in Soweto"
              onChange={(e) => setAudience(e.target.value)} />
          </label>
          <label className="field">
            <span className="field-label">What makes you different? (optional)</span>
            <textarea className="field-input" rows={2} maxLength={300} value={different}
              placeholder="e.g. Everything is cooked fresh on the day"
              onChange={(e) => setDifferent(e.target.value)} />
            <span className="field-help">Only share things that are true. We never add years, prices or reviews you didn&apos;t give us.</span>
          </label>
          {error ? <Alert kind="error">{error}</Alert> : null}
          <div className="panel-actions">
            <Button onClick={write} disabled={busy !== null || left === 0}>
              {busy === "write" ? "Writing your website…" : draft ? "Write it again" : "Write my website"}
            </Button>
            <Button variant="ghost" onClick={() => { setOpen(false); setDraft(null); setError(null); }} disabled={busy !== null}>
              Cancel
            </Button>
          </div>
          {busy === "write" ? <p className="field-help">This usually takes 10 to 30 seconds.</p> : null}

          {draft ? (
            <div className="ai-site-results">
              <h3>Here&apos;s what we wrote</h3>
              <p className="field-help">Tick the parts you want. Ticked parts replace the words you have now.</p>
              {draft.sections.map((p) => {
                const text = preview(p.content);
                return (
                  <label className={`ai-site-card ${chosen[p.sectionId] ? "on" : ""}`} key={p.sectionId}>
                    <input type="checkbox" checked={!!chosen[p.sectionId]}
                      onChange={(e) => setChosen((c) => ({ ...c, [p.sectionId]: e.target.checked }))} />
                    <span>
                      <strong>{SECTION_LABELS[p.type] ?? p.type}</strong>
                      {text.heading ? <em>{text.heading}</em> : null}
                      {text.lines.map((l, i) => <span className="ai-site-line" key={i}>{l}</span>)}
                    </span>
                  </label>
                );
              })}
              <div className="panel-actions">
                <Button className="btn-lg" onClick={apply} disabled={picked === 0 || busy !== null}>
                  {busy === "apply" ? "Saving…" : picked === 0 ? "Tick at least one part" : `Use ${picked} ${picked === 1 ? "part" : "parts"}`}
                </Button>
              </div>
            </div>
          ) : null}
        </>
      )}
    </section>
  );
}
