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
};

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
