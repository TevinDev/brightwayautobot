"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { fetchAssetObjectUrl, type TemplatePreview } from "@/lib/api";
import { Button, StatusBadge } from "@/components/ui";
import ScaledPreview from "@/components/site/ScaledPreview";

const SECTION_NAMES: Record<string, string> = {
  HERO: "Welcome banner",
  ABOUT: "About us",
  SERVICES: "Services or menu",
  GALLERY: "Picture gallery",
  HOURS: "Opening hours",
  LOCATION: "Location",
  CONTACT: "Contact",
  WHATSAPP_CTA: "WhatsApp button",
  TESTIMONIALS: "Customer reviews",
  FAQ: "Questions and answers",
  STATS: "Figures",
  PROCESS: "How we work",
  WHY_US: "Why choose us",
};

/** Short plain-language note on who each look suits. */
const BEST_FOR: Record<string, string> = {
  "service-business": "Tradespeople and local services that want to be found and called.",
  "salon-beauty": "Salons, barbers and beauty: services first, then your work.",
  restaurant: "Restaurants and food businesses: your menu and pictures up front.",
  "retail-clothing": "Shops and clothing: pictures lead, then what you sell.",
  "professional-services": "Consultants and freelancers: build trust, then explain what you do.",
  "startup-corporate": "Startups and companies: your story and what you offer.",
  "studio-showcase": "Photographers, designers and creatives: your work first, full-screen.",
  "boutique-luxe": "Boutiques, salons and restaurants that want an elegant, high-end feel.",
  "impact-agency": "Agencies and bold brands: dark, confident and hard to ignore.",
};

function sectionList(p: TemplatePreview) {
  return (p.site.pages[0]?.sections ?? []).map((s) => SECTION_NAMES[s.type] ?? s.type);
}

type Props = {
  businessId: string;
  /** The owner's business category, used to recommend a look. */
  category: string;
  previews: TemplatePreview[];
  busy: boolean;
  /** "create" picks the first look; "change" switches an existing website to another look. */
  mode?: "create" | "change";
  onChoose: (code: string) => void;
};

/** Looks the owner can use come first (recommended on top), locked ones last. */
function ordered(previews: TemplatePreview[], category: string) {
  const rank = (p: TemplatePreview) => (p.locked ? 2 : p.categories.includes(category) ? 0 : 1);
  return [...previews].sort((a, b) => rank(a) - rank(b));
}

export default function TemplateChooser({ businessId, category, previews, busy, mode = "create", onChoose }: Props) {
  const [open, setOpen] = useState<TemplatePreview | null>(null);
  const [logo, setLogo] = useState<Record<string, string>>({});
  const logoId = previews[0]?.site.brand?.logoAssetId;

  // The logo is private to the owner, so it is fetched with their sign-in.
  useEffect(() => {
    if (!logoId || logo[logoId]) return;
    fetchAssetObjectUrl(businessId, logoId).then((url) => url && setLogo((m) => ({ ...m, [logoId]: url })));
  }, [businessId, logoId, logo]);
  const imageUrl = (id: string) => logo[id];

  return (
    <>
      <div className="tpl-grid">
        {ordered(previews, category).map((p) => {
          const isRecommended = !p.locked && p.categories.includes(category);
          return (
            <article key={p.code} className={`tpl-card ${isRecommended ? "tpl-recommended" : ""} ${p.locked ? "tpl-locked" : ""}`}>
              <button type="button" className="tpl-preview-btn" onClick={() => setOpen(p)}
                aria-label={`Preview the ${p.name} look`}>
                <ScaledPreview site={p.site} imageUrl={imageUrl} ratio={0.9} label={`Preview of the ${p.name} look`} />
                <span className="tpl-zoom">Preview full size</span>
                {p.locked ? <span className="tpl-lock">{p.requiredPlan} plan</span> : null}
              </button>
              <div className="tpl-body">
                <div className="tpl-title">
                  <h3>{p.name}</h3>
                  {p.current ? (
                    <StatusBadge tone="neutral">Your current look</StatusBadge>
                  ) : isRecommended ? (
                    <StatusBadge tone="ok">Recommended</StatusBadge>
                  ) : null}
                </div>
                <p className="tpl-best">{BEST_FOR[p.code] ?? ""}</p>
                <p className="tpl-sections">{sectionList(p).join(" · ")}</p>
                <div className="tpl-actions">
                  <Button variant="secondary" onClick={() => setOpen(p)}>Preview</Button>
                  <ChooseButton preview={p} mode={mode} busy={busy} onChoose={() => onChoose(p.code)} />
                </div>
              </div>
            </article>
          );
        })}
      </div>

      {open ? (
        <PreviewDialog preview={open} imageUrl={imageUrl} busy={busy} mode={mode} onClose={() => setOpen(null)}
          onChoose={() => onChoose(open.code)} />
      ) : null}
    </>
  );
}

/** "Use this look", or the way to unlock it when the plan doesn't include it. */
function ChooseButton({ preview, mode, busy, onChoose }: {
  preview: TemplatePreview;
  mode: "create" | "change";
  busy: boolean;
  onChoose: () => void;
}) {
  if (preview.locked) {
    return (
      <Link href="/billing" className="btn btn-primary">
        Upgrade to {preview.requiredPlan}
      </Link>
    );
  }
  if (preview.current) {
    return <Button disabled>Current look</Button>;
  }
  return (
    <Button disabled={busy} onClick={onChoose}>
      {busy ? "Setting up…" : mode === "change" ? "Switch to this look" : "Use this look"}
    </Button>
  );
}

function PreviewDialog({ preview, imageUrl, busy, mode, onClose, onChoose }: {
  preview: TemplatePreview;
  imageUrl: (assetId: string) => string | undefined;
  busy: boolean;
  mode: "create" | "change";
  onClose: () => void;
  onChoose: () => void;
}) {
  const closeRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const previous = document.activeElement as HTMLElement | null;
    closeRef.current?.focus();
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && onClose();
    document.addEventListener("keydown", onKey);
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.style.overflow = "";
      previous?.focus();
    };
  }, [onClose]);

  return (
    <div className="tpl-dialog-backdrop" onClick={onClose}>
      <div className="tpl-dialog" role="dialog" aria-modal="true" aria-label={`${preview.name} preview`}
        onClick={(e) => e.stopPropagation()}>
        <header className="tpl-dialog-head">
          <div>
            <h2>
              {preview.name}{" "}
              {preview.locked ? <StatusBadge tone="warn">{preview.requiredPlan} plan and above</StatusBadge> : null}
            </h2>
            <p>This is how your website would look with your name, logo and colours.</p>
          </div>
          <div className="tpl-dialog-actions">
            <ChooseButton preview={preview} mode={mode} busy={busy} onChoose={onChoose} />
            <button ref={closeRef} type="button" className="btn btn-ghost" onClick={onClose}>Close</button>
          </div>
        </header>
        <div className="tpl-dialog-body">
          <div className="tpl-dialog-frame">
            <ScaledPreview site={preview.site} imageUrl={imageUrl} ratio="auto" label={`Full preview of the ${preview.name} look`} />
          </div>
        </div>
      </div>
    </div>
  );
}
