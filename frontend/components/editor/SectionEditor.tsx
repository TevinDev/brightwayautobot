"use client";

import { useState } from "react";
import { uploadWebsiteImage, type SectionView } from "@/lib/api";
import { Alert, Button, Field } from "@/components/ui";

type Props = {
  section: SectionView;
  businessId: string;
  imageUrl: (assetId: string) => string | undefined;
  onChange: (content: Record<string, unknown>) => void;
  error?: string | null;
};

type Service = { name: string; description?: string; price?: string };

const MAX_ITEMS = 12;

export const SECTION_LABELS: Record<string, string> = {
  HERO: "Top of your page",
  ABOUT: "About you",
  SERVICES: "What you offer",
  GALLERY: "Pictures",
  HOURS: "Opening hours",
  LOCATION: "Where to find you",
  CONTACT: "Contact details",
  WHATSAPP_CTA: "WhatsApp button",
  TESTIMONIALS: "Customer reviews",
  FAQ: "Questions and answers",
  STATS: "Figures",
  PROCESS: "How you work",
  WHY_US: "Why choose you",
};

type Review = { quote: string; name?: string };
type Question = { question: string; answer: string };
const MAX_REVIEWS = 6;

function toReviews(v: unknown): Review[] {
  return Array.isArray(v) ? (v as Review[]).filter((x) => x && typeof x.quote === "string") : [];
}
function toQuestions(v: unknown): Question[] {
  return Array.isArray(v) ? (v as Question[]).filter((x) => x && typeof x.question === "string") : [];
}

type Stat = { value: string; label: string };
type Titled = { title: string; description?: string };
const MAX_STATS = 4;
const MAX_TITLED = 6;

function toStats(v: unknown): Stat[] {
  return Array.isArray(v) ? (v as Stat[]).filter((x) => x && typeof x.value === "string") : [];
}
function toTitled(v: unknown): Titled[] {
  return Array.isArray(v) ? (v as Titled[]).filter((x) => x && typeof x.title === "string") : [];
}

function s(content: Record<string, unknown>, key: string) {
  const v = content[key];
  return typeof v === "string" ? v : "";
}

function toServices(v: unknown): Service[] {
  return Array.isArray(v) ? (v as Service[]).filter((x) => x && typeof x.name === "string") : [];
}

function toIds(v: unknown): string[] {
  return Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : [];
}

export default function SectionEditor({ section, businessId, imageUrl, onChange, error }: Props) {
  const c = section.content;
  const set = (patch: Record<string, unknown>) => onChange({ ...c, ...patch });
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);

  async function upload(files: FileList | null, onDone: (assetId: string) => void) {
    if (!files || files.length === 0) return;
    setUploading(true);
    setUploadError(null);
    try {
      for (const file of Array.from(files)) {
        const { assetId } = await uploadWebsiteImage(businessId, file);
        onDone(assetId);
      }
    } catch (e) {
      setUploadError(e instanceof Error ? e.message : "We couldn't upload that picture.");
    } finally {
      setUploading(false);
    }
  }

  const header = (
    <>
      <h3 style={{ marginTop: 0 }}>{SECTION_LABELS[section.type] ?? section.type}</h3>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {uploadError ? <Alert kind="error">{uploadError}</Alert> : null}
    </>
  );

  switch (section.type) {
    case "HERO": {
      const img = s(c, "imageAssetId");
      return (
        <div>
          {header}
          <Field label="Main heading" id="hero-headline" value={s(c, "headline")} maxLength={120}
            onChange={(e) => set({ headline: e.target.value })} />
          <Field label="Short description" id="hero-sub" value={s(c, "subheadline")} maxLength={240}
            onChange={(e) => set({ subheadline: e.target.value })} />
          <Field label="Button text" id="hero-cta" value={s(c, "ctaLabel")} maxLength={40}
            help="Shown when you have a WhatsApp number."
            onChange={(e) => set({ ctaLabel: e.target.value })} />
          <div className="field">
            <span className="field-label">Background picture</span>
            {img && imageUrl(img) ? (
              <div className="thumb-row">
                <div className="thumb">
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img src={imageUrl(img)} alt="Current background" />
                  <button type="button" aria-label="Remove picture" onClick={() => set({ imageAssetId: "" })}>×</button>
                </div>
              </div>
            ) : null}
            <label className="btn btn-secondary" style={{ cursor: "pointer" }}>
              {uploading ? "Uploading…" : img ? "Change picture" : "Choose a picture"}
              <input type="file" accept="image/png,image/jpeg,image/webp" style={{ display: "none" }}
                onChange={(e) => upload(e.target.files, (id) => set({ imageAssetId: id }))} />
            </label>
          </div>
        </div>
      );
    }
    case "ABOUT":
      return (
        <div>
          {header}
          <Field label="Heading" id="about-title" value={s(c, "title")} maxLength={80}
            onChange={(e) => set({ title: e.target.value })} />
          <label className="field">
            <span className="field-label">Your story</span>
            <textarea className="field-input" value={s(c, "body")} maxLength={2000}
              onChange={(e) => set({ body: e.target.value })} />
          </label>
        </div>
      );
    case "SERVICES": {
      const items = toServices(c.items);
      const update = (i: number, patch: Partial<Service>) =>
        set({ items: items.map((it, idx) => (idx === i ? { ...it, ...patch } : it)) });
      return (
        <div>
          {header}
          <Field label="Heading" id="svc-title" value={s(c, "title")} maxLength={80}
            onChange={(e) => set({ title: e.target.value })} />
          {items.map((it, i) => (
            <div className="card" key={i} style={{ margin: "8px 0" }}>
              <Field label="Name" id={`svc-name-${i}`} value={it.name} maxLength={80}
                onChange={(e) => update(i, { name: e.target.value })} />
              <Field label="Description (optional)" id={`svc-desc-${i}`} value={it.description ?? ""} maxLength={240}
                onChange={(e) => update(i, { description: e.target.value })} />
              <Field label="Price (optional)" id={`svc-price-${i}`} value={it.price ?? ""} maxLength={40}
                placeholder="e.g. R250"
                onChange={(e) => update(i, { price: e.target.value })} />
              <Button variant="ghost" type="button" onClick={() => set({ items: items.filter((_, idx) => idx !== i) })}>
                Remove this one
              </Button>
            </div>
          ))}
          <Button variant="secondary" type="button" disabled={items.length >= MAX_ITEMS}
            onClick={() => set({ items: [...items, { name: "New item" }] })}>
            Add another
          </Button>
        </div>
      );
    }
    case "GALLERY": {
      const list = toIds(c.imageAssetIds);
      return (
        <div>
          {header}
          <Field label="Heading" id="gal-title" value={s(c, "title")} maxLength={80}
            onChange={(e) => set({ title: e.target.value })} />
          <div className="thumb-row">
            {list.map((id) => (
              <div className="thumb" key={id}>
                {imageUrl(id) ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={imageUrl(id)} alt="" />
                ) : null}
                <button type="button" aria-label="Remove picture"
                  onClick={() => set({ imageAssetIds: list.filter((x) => x !== id) })}>×</button>
              </div>
            ))}
          </div>
          <label className="btn btn-secondary" style={{ cursor: "pointer" }}>
            {uploading ? "Uploading…" : "Add pictures"}
            <input type="file" multiple accept="image/png,image/jpeg,image/webp" style={{ display: "none" }}
              disabled={list.length >= MAX_ITEMS}
              onChange={(e) => {
                const added: string[] = [];
                upload(e.target.files, (id) => {
                  added.push(id);
                  set({ imageAssetIds: [...list, ...added].slice(0, MAX_ITEMS) });
                });
              }} />
          </label>
          <p className="field-help">Up to {MAX_ITEMS} pictures, each under 5MB (PNG, JPG or WEBP).</p>
        </div>
      );
    }
    case "TESTIMONIALS": {
      const items = toReviews(c.items);
      const update = (i: number, patch: Partial<Review>) =>
        set({ items: items.map((it, idx) => (idx === i ? { ...it, ...patch } : it)) });
      return (
        <div>
          {header}
          <Field label="Heading" id="rev-title" value={s(c, "title")} maxLength={80}
            onChange={(e) => set({ title: e.target.value })} />
          <p className="field-help">
            Only use real reviews, and ask the customer if you may share their words.
          </p>
          {items.map((it, i) => (
            <div className="card" key={i} style={{ margin: "8px 0" }}>
              <label className="field">
                <span className="field-label">What they said</span>
                <textarea className="field-input" rows={3} value={it.quote} maxLength={300}
                  onChange={(e) => update(i, { quote: e.target.value })} />
              </label>
              <Field label="Their name (optional)" id={`rev-name-${i}`} value={it.name ?? ""} maxLength={80}
                onChange={(e) => update(i, { name: e.target.value })} />
              <Button variant="ghost" type="button" onClick={() => set({ items: items.filter((_, idx) => idx !== i) })}>
                Remove this review
              </Button>
            </div>
          ))}
          <Button variant="secondary" type="button" disabled={items.length >= MAX_REVIEWS}
            onClick={() => set({ items: [...items, { quote: "Write what the customer said here." }] })}>
            Add a review
          </Button>
        </div>
      );
    }
    case "FAQ": {
      const items = toQuestions(c.items);
      const update = (i: number, patch: Partial<Question>) =>
        set({ items: items.map((it, idx) => (idx === i ? { ...it, ...patch } : it)) });
      return (
        <div>
          {header}
          <Field label="Heading" id="faq-title" value={s(c, "title")} maxLength={80}
            onChange={(e) => set({ title: e.target.value })} />
          {items.map((it, i) => (
            <div className="card" key={i} style={{ margin: "8px 0" }}>
              <Field label="Question" id={`faq-q-${i}`} value={it.question} maxLength={120}
                onChange={(e) => update(i, { question: e.target.value })} />
              <label className="field">
                <span className="field-label">Answer</span>
                <textarea className="field-input" rows={3} value={it.answer} maxLength={500}
                  onChange={(e) => update(i, { answer: e.target.value })} />
              </label>
              <Button variant="ghost" type="button" onClick={() => set({ items: items.filter((_, idx) => idx !== i) })}>
                Remove this question
              </Button>
            </div>
          ))}
          <Button variant="secondary" type="button" disabled={items.length >= MAX_ITEMS}
            onClick={() => set({ items: [...items, { question: "New question", answer: "Your answer" }] })}>
            Add a question
          </Button>
        </div>
      );
    }
    case "STATS": {
      const items = toStats(c.items);
      const update = (i: number, patch: Partial<Stat>) =>
        set({ items: items.map((it, idx) => (idx === i ? { ...it, ...patch } : it)) });
      return (
        <div>
          {header}
          <p className="field-help">
            Only use figures that are true, for example “10+” and “Years in business”. Figures you haven’t filled in stay hidden.
          </p>
          {items.map((it, i) => (
            <div className="card" key={i} style={{ margin: "8px 0" }}>
              <Field label="Number" id={`stat-value-${i}`} value={it.value} maxLength={12} placeholder="e.g. 10+"
                onChange={(e) => update(i, { value: e.target.value })} />
              <Field label="What it counts" id={`stat-label-${i}`} value={it.label} maxLength={40}
                placeholder="e.g. Years in business"
                onChange={(e) => update(i, { label: e.target.value })} />
              <Button variant="ghost" type="button" onClick={() => set({ items: items.filter((_, idx) => idx !== i) })}>
                Remove this one
              </Button>
            </div>
          ))}
          <Button variant="secondary" type="button" disabled={items.length >= MAX_STATS}
            onClick={() => set({ items: [...items, { value: "", label: "" }] })}>
            Add a figure
          </Button>
        </div>
      );
    }
    case "PROCESS":
    case "WHY_US": {
      const isProcess = section.type === "PROCESS";
      const items = toTitled(c.items);
      const update = (i: number, patch: Partial<Titled>) =>
        set({ items: items.map((it, idx) => (idx === i ? { ...it, ...patch } : it)) });
      return (
        <div>
          {header}
          <Field label="Heading" id="ti-title" value={s(c, "title")} maxLength={80}
            onChange={(e) => set({ title: e.target.value })} />
          <Field label="Short introduction (optional)" id="ti-intro" value={s(c, "intro")} maxLength={240}
            onChange={(e) => set({ intro: e.target.value })} />
          {items.map((it, i) => (
            <div className="card" key={i} style={{ margin: "8px 0" }}>
              <Field label={isProcess ? `Step ${i + 1}` : "Reason"} id={`ti-name-${i}`} value={it.title} maxLength={60}
                onChange={(e) => update(i, { title: e.target.value })} />
              <Field label="Description (optional)" id={`ti-desc-${i}`} value={it.description ?? ""} maxLength={240}
                onChange={(e) => update(i, { description: e.target.value })} />
              <Button variant="ghost" type="button" onClick={() => set({ items: items.filter((_, idx) => idx !== i) })}>
                {isProcess ? "Remove this step" : "Remove this reason"}
              </Button>
            </div>
          ))}
          <Button variant="secondary" type="button" disabled={items.length >= MAX_TITLED}
            onClick={() => set({ items: [...items, { title: isProcess ? "New step" : "New reason" }] })}>
            {isProcess ? "Add a step" : "Add a reason"}
          </Button>
        </div>
      );
    }
    default:
      return (
        <div>
          {header}
          <Field label="Heading" id="gen-title" value={s(c, "title")} maxLength={80}
            onChange={(e) => set({ title: e.target.value })} />
          {section.type === "WHATSAPP_CTA" ? (
            <Field label="Message above the button" id="gen-note" value={s(c, "note")} maxLength={160}
              onChange={(e) => set({ note: e.target.value })} />
          ) : null}
          <p className="field-help">
            {section.type === "HOURS" && "Your opening hours come from the “My details” tab."}
            {section.type === "LOCATION" && "Your area comes from the “My details” tab."}
            {section.type === "CONTACT" && "Your phone, WhatsApp and email come from the “My details” tab."}
            {section.type === "WHATSAPP_CTA" && "The button uses your WhatsApp number from the “My details” tab."}
          </p>
        </div>
      );
  }
}
