"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  getMe,
  getAccessToken,
  getStarterKit,
  renderLogoPreview,
  saveBrandFromTemplate,
  uploadLogo,
  updateLook,
  getBrand,
  getBrandVersions,
  revertBrand,
  fetchLogo,
  type Palette,
  type FontPairing,
  type LogoTemplateInfo,
  type Brand,
} from "@/lib/api";
import { Alert, Button, Card, PageHeader, Stepper } from "@/components/ui";
import { Icon } from "@/components/icons";
import { fontStack } from "@/lib/font-stacks";
import AiLogoSuggest from "@/components/brand/AiLogoSuggest";
import { pickBusiness } from "@/lib/active-business";

async function saveOnboardingLogoStep(data: Record<string, unknown>) {
  const base = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";
  const token = getAccessToken();
  await fetch(`${base}/api/v1/onboarding/step/logo`, {
    method: "PUT",
    credentials: "include",
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify(data),
  }).catch(() => {});
}

/** The logo route needs the sign-in token, which an <img src> cannot send, so it is fetched and shown from memory. */
function AuthedLogo({ businessId, version, alt }: { businessId: string; version: number; alt: string }) {
  const [src, setSrc] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let url: string | null = null;
    let cancelled = false;
    setFailed(false);
    fetchLogo(businessId)
      .then((blob) => {
        if (cancelled) return;
        url = URL.createObjectURL(blob);
        setSrc(url);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      });
    return () => {
      cancelled = true;
      if (url) URL.revokeObjectURL(url);
    };
  }, [businessId, version]);
  if (failed) return <p className="field-help">We couldn&apos;t load your logo. Please refresh the page.</p>;
  if (!src) return null;
  // eslint-disable-next-line @next/next/no-img-element
  return <img src={src} alt={alt} />;
}

async function downloadLogo(businessId: string, format: "svg" | "png", filename: string) {
  try {
    const url = URL.createObjectURL(await fetchLogo(businessId, format));
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
  } catch {
    window.alert("We couldn't download your logo. Please try again.");
  }
}

export default function BrandPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [businessName, setBusinessName] = useState("");
  const [setupDone, setSetupDone] = useState(false);
  const [palettes, setPalettes] = useState<Palette[]>([]);
  const [fonts, setFonts] = useState<FontPairing[]>([]);
  const [templates, setTemplates] = useState<LogoTemplateInfo[]>([]);
  const [brand, setBrand] = useState<Brand | null>(null);
  const [versions, setVersions] = useState<{ version: number; createdAt: string | null }[]>([]);

  const [mode, setMode] = useState<"choose" | "create" | "upload" | "saved">("choose");
  const [templateCode, setTemplateCode] = useState<string | null>(null);
  const [paletteId, setPaletteId] = useState<string | null>(null);
  const [fontId, setFontId] = useState<string | null>(null);
  const [previewSvg, setPreviewSvg] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [wantsUpload, setWantsUpload] = useState(false);
  const [editingLook, setEditingLook] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    (async () => {
      const me = await getMe();
      const chosen = pickBusiness(me.businesses);
      const id = chosen?.id;
      if (!id) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(id);
      setBusinessName(chosen?.name ?? "");
      setSetupDone(me.onboarding.completed);
      const kit = await getStarterKit(id);
      setPalettes(kit.palettes);
      setFonts(kit.fonts);
      setTemplates(kit.templates);
      setPaletteId((p) => p ?? kit.palettes[0]?.id ?? null);
      setFontId((f) => f ?? kit.fonts[0]?.id ?? null);
      setTemplateCode((t) => t ?? kit.templates[0]?.code ?? null);
      try {
        const b = await getBrand(id);
        setBrand(b);
        if (b.paletteId) setPaletteId(b.paletteId);
        if (b.fontId) setFontId(b.fontId);
        if (b.templateCode) setTemplateCode(b.templateCode);
        setMode("saved");
        setVersions(await getBrandVersions(id));
      } catch {
        // No brand yet. If the person already told us what they want (from onboarding), skip the question.
        const wanted = new URLSearchParams(window.location.search).get("logo");
        if (wanted === "create") setMode("create");
        else if (wanted === "upload") setWantsUpload(true);
      }
    })().catch(() => router.push("/login"));
  }, [router]);

  const refreshPreview = useCallback(async () => {
    if (!businessId || !templateCode || !paletteId || !fontId) return;
    try {
      const svg = await renderLogoPreview(businessId, templateCode, paletteId, fontId);
      setPreviewSvg(svg);
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't draw the preview.");
    }
  }, [businessId, templateCode, paletteId, fontId]);

  useEffect(() => {
    if (mode === "create") refreshPreview();
  }, [mode, refreshPreview]);

  async function saveBrand() {
    if (!businessId || !templateCode || !paletteId || !fontId) return;
    setBusy(true);
    setError(null);
    try {
      const b = await saveBrandFromTemplate(businessId, templateCode, paletteId, fontId);
      setBrand(b);
      setSaved(true);
      setVersions(await getBrandVersions(businessId));
      setMode("saved");
      await saveOnboardingLogoStep({ templateCode, paletteId, fontId });
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't save your brand.");
    } finally {
      setBusy(false);
    }
  }

  async function onUpload(file: File) {
    if (!businessId) return;
    setBusy(true);
    setError(null);
    try {
      const b = await uploadLogo(businessId, file);
      setBrand(b);
      setMode("saved");
      setVersions(await getBrandVersions(businessId));
      await saveOnboardingLogoStep({ uploaded: true });
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't save that image.");
    } finally {
      setBusy(false);
    }
  }

  async function changeLook() {
    if (!businessId || !paletteId || !fontId) return;
    setBusy(true);
    try {
      const b = await updateLook(businessId, paletteId, fontId);
      setBrand(b);
      setVersions(await getBrandVersions(businessId));
      setEditingLook(false);
      setNotice("Your new colours and lettering are saved. Publish your website to show them to visitors.");
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't save your look.");
    } finally {
      setBusy(false);
    }
  }

  async function doRevert(version: number) {
    if (!businessId) return;
    setBusy(true);
    setError(null);
    try {
      const b = await revertBrand(businessId, version);
      setBrand(b);
      if (b.paletteId) setPaletteId(b.paletteId);
      if (b.fontId) setFontId(b.fontId);
      setVersions(await getBrandVersions(businessId));
      setNotice(`Version ${version} is back.`);
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't go back to that version.");
    } finally {
      setBusy(false);
    }
  }

  // small helper for the base URL in onboarding step calls

  const brandSteps = ["Your business", "Your logo", "Your look", "Your plan"];

  return (
    <div className="app-page">
      <PageHeader
        eyebrow="Brand"
        title="Logo and colours"
        subtitle="Your logo, colours and lettering are used across your website automatically."
      />
      {mode !== "saved" ? <Stepper current={1} steps={brandSteps} /> : null}
      {error ? <Alert kind="error">{error}</Alert> : null}
      {saved ? <Alert kind="success">Saved. Your brand is safe and you can change it any time.</Alert> : null}
      {notice ? <Alert kind="success">{notice}</Alert> : null}

      {mode === "choose" && (
        <>
          <p className="section-intro">{wantsUpload ? "Upload your logo" : "Do you already have a logo?"}</p>
          <div className="option-grid">
            {wantsUpload ? null : (
              <button type="button" className="option-card option-card-feature" onClick={() => setMode("create")}>
                <span className="option-icon"><Icon name="sparkle" size={24} /></span>
                <span className="option-title">Create one for me</span>
                <span className="option-text">
                  Describe what you want and our AI drafts logos for you, or design one from our templates.
                </span>
                <span className="option-cta">Design my logo <Icon name="arrow" size={16} /></span>
              </button>
            )}
            <label className="option-card">
              <span className="option-icon option-icon-plain"><Icon name="upload" size={24} /></span>
              <span className="option-title">I have a logo</span>
              <span className="option-text">Upload your image (PNG, JPG, WEBP or SVG, up to 5MB).</span>
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp,image/svg+xml"
                className="visually-hidden"
                onChange={(e) => {
                  const f = e.target.files?.[0];
                  if (f) onUpload(f);
                }}
              />
              <span className="option-cta">{busy ? "Uploading…" : <>Choose my image <Icon name="arrow" size={16} /></>}</span>
            </label>
          </div>
          {wantsUpload ? (
            <Button variant="ghost" onClick={() => setWantsUpload(false)}>
              I don&apos;t have one. Show me other options
            </Button>
          ) : null}
        </>
      )}

      {mode === "create" && businessId && (
        <AiLogoSuggest
          businessId={businessId}
          businessName={businessName}
          paletteId={paletteId}
          fontId={fontId}
          onSaved={async (b, detail) => {
            setBrand(b);
            setSaved(true);
            setMode("saved");
            setVersions(await getBrandVersions(businessId));
            await saveOnboardingLogoStep(detail);
          }}
        />
      )}

      {mode === "create" && (
        <div className="designer">
          <Card>
            <h2>Or design it yourself</h2>
            <p className="panel-text">Pick a design, colours and lettering. Your logo updates as you go.</p>

            <h3 className="step-head"><span>1</span> Choose a design</h3>
            <div className="template-grid">
              {templates.map((t) => (
                <button
                  key={t.code}
                  type="button"
                  aria-pressed={templateCode === t.code}
                  className={`template-card ${templateCode === t.code ? "selected" : ""}`}
                  onClick={() => setTemplateCode(t.code)}
                >
                  {t.name}
                </button>
              ))}
            </div>

            <h3 className="step-head"><span>2</span> Choose your colours</h3>
            <PaletteGrid palettes={palettes} value={paletteId} onChange={setPaletteId} />

            <h3 className="step-head"><span>3</span> Choose your lettering</h3>
            <FontGrid fonts={fonts} value={fontId} onChange={setFontId} sample={businessName || "Your business"} />
          </Card>

          <aside className="designer-preview">
            <Card>
              <h3 className="designer-preview-title">Your logo</h3>
              <div
                className="logo-preview"
                role="img"
                dangerouslySetInnerHTML={{ __html: previewSvg || "" }}
                aria-label={`${businessName} logo preview`}
              />
              <Button className="btn-lg btn-block" onClick={saveBrand} disabled={busy || !previewSvg}>
                {busy ? "Saving…" : "Save my brand"}
              </Button>
              {brand ? (
                <Button variant="ghost" className="btn-block" onClick={() => setMode("saved")}>
                  Keep my current logo
                </Button>
              ) : null}
            </Card>
          </aside>
        </div>
      )}

      {mode === "saved" && brand && businessId && (() => {
        const palette = palettes.find((p) => p.id === brand.paletteId);
        const font = fonts.find((f) => f.id === brand.fontId);
        const swatches = palette
          ? ([["Main", palette.primary], ["Second", palette.secondary], ["Accent", palette.accent], ["Text", palette.ink], ["Background", palette.background]] as [string, string][])
          : [];
        return (
          <>
            <section className="brand-kit" aria-labelledby="brand-kit-title">
              <div className="brand-kit-logo">
                <div className="logo-stage">
                  <AuthedLogo businessId={businessId} version={brand.version} alt={`${businessName} logo`} />
                </div>
                <div className="brand-kit-actions">
                  <button type="button" className="btn btn-secondary" onClick={() => downloadLogo(businessId, "png", `${businessName}-logo.png`)}>
                    <Icon name="download" size={18} /> PNG
                  </button>
                  <button type="button" className="btn btn-secondary" onClick={() => downloadLogo(businessId, "svg", `${businessName}-logo.svg`)}>
                    <Icon name="download" size={18} /> SVG
                  </button>
                  <Button variant="ghost" onClick={() => setMode("create")}>
                    Change my logo
                  </Button>
                </div>
              </div>

              <div className="brand-kit-info">
                <div className="panel-head">
                  <h2 className="panel-title" id="brand-kit-title">Your brand</h2>
                  <span className="panel-meta">Version {brand.version}</span>
                </div>

                <div className="brand-block">
                  <span className="brand-block-label">Colours{palette ? ` · ${palette.name}` : ""}</span>
                  {swatches.length ? (
                    <ul className="brand-swatches">
                      {swatches.map(([label, hex]) => (
                        <li key={label}>
                          <span className="brand-swatch" style={{ background: hex }} />
                          <span className="brand-swatch-text">
                            <strong>{label}</strong>
                            <small>{hex.toUpperCase()}</small>
                          </span>
                        </li>
                      ))}
                    </ul>
                  ) : (
                    <p className="panel-text">Your colours come from your logo.</p>
                  )}
                </div>

                <div className="brand-block">
                  <span className="brand-block-label">Lettering{font ? ` · ${font.mood}` : ""}</span>
                  {font ? (
                    <div className="brand-type">
                      <span className="brand-type-heading" style={{ fontFamily: fontStack(font.heading, "sans") }}>{businessName || "Your business"}</span>
                      <span className="brand-type-body" style={{ fontFamily: fontStack(font.body, "sans") }}>
                        Headings in {font.heading}, everything else in {font.body}.
                      </span>
                    </div>
                  ) : (
                    <p className="panel-text">We use clear, easy-to-read lettering.</p>
                  )}
                </div>

                {!editingLook ? (
                  <div className="panel-actions">
                    <Button variant="secondary" onClick={() => setEditingLook(true)}>
                      Change colours and lettering
                    </Button>
                  </div>
                ) : null}
              </div>
            </section>

            {editingLook ? (
              <section className="panel brand-edit" aria-labelledby="brand-edit-title">
                <div className="panel-head">
                  <h2 className="panel-title" id="brand-edit-title">Change colours and lettering</h2>
                  <Button
                    variant="ghost"
                    onClick={() => {
                      setEditingLook(false);
                      setPaletteId(brand.paletteId ?? palettes[0]?.id ?? null);
                      setFontId(brand.fontId ?? fonts[0]?.id ?? null);
                    }}
                  >
                    Cancel
                  </Button>
                </div>
                <p className="panel-text">Your logo keeps its design. Your website uses the new colours and lettering after you publish.</p>
                <h3 className="step-head"><span>1</span> Colours</h3>
                <PaletteGrid palettes={palettes} value={paletteId} onChange={setPaletteId} />
                <h3 className="step-head"><span>2</span> Lettering</h3>
                <FontGrid fonts={fonts} value={fontId} onChange={setFontId} sample={businessName || "Your business"} />
                <div className="panel-actions">
                  <Button
                    onClick={() => changeLook()}
                    disabled={busy || (paletteId === brand.paletteId && fontId === brand.fontId)}
                  >
                    {busy ? "Saving…" : "Save colours and lettering"}
                  </Button>
                </div>
              </section>
            ) : null}

            <div className="brand-lower">
              {versions.length > 1 ? (
                <section className="panel">
                  <div className="panel-head">
                    <h2 className="panel-title">Saved versions</h2>
                    <Icon name="history" size={20} />
                  </div>
                  <p className="panel-text">You can always go back to an earlier look.</p>
                  <ul className="versions">
                    {versions.map((v) => (
                      <li key={v.version} className={v.version === brand.version ? "current" : ""}>
                        <span className="versions-dot" aria-hidden="true" />
                        <span className="versions-text">
                          <strong>Version {v.version}</strong>
                          {v.createdAt ? (
                            <small>{new Date(v.createdAt).toLocaleDateString("en-ZA", { day: "numeric", month: "short", year: "numeric" })}</small>
                          ) : null}
                        </span>
                        {v.version === brand.version ? (
                          <span className="status status-ok">Current</span>
                        ) : (
                          <button type="button" className="panel-link" onClick={() => doRevert(v.version)} disabled={busy}>
                            Go back to this
                          </button>
                        )}
                      </li>
                    ))}
                  </ul>
                </section>
              ) : null}

              <section className="panel next-card">
                <span className="next-icon"><Icon name="website" size={22} /></span>
                <h2 className="panel-title">What&apos;s next?</h2>
                <p className="panel-text">Your logo and colours flow into your website by themselves.</p>
                <div className="panel-actions">
                  {setupDone ? (
                    <Button onClick={() => router.push("/website")}>Go to my website</Button>
                  ) : (
                    <Button onClick={() => router.push("/onboarding")}>Continue setup</Button>
                  )}
                </div>
              </section>
            </div>
          </>
        );
      })()}
    </div>
  );
}

function PaletteGrid({ palettes, value, onChange }: { palettes: Palette[]; value: string | null; onChange: (id: string) => void }) {
  return (
    <div className="palette-grid">
      {palettes.map((p) => (
        <button
          key={p.id}
          type="button"
          aria-pressed={value === p.id}
          className={`palette-card ${value === p.id ? "selected" : ""}`}
          onClick={() => onChange(p.id)}
        >
          <span className="palette-strip" aria-hidden="true">
            <span style={{ background: p.primary }} />
            <span style={{ background: p.secondary }} />
            <span style={{ background: p.accent }} />
          </span>
          <span className="palette-name">{p.name}</span>
          {value === p.id ? <span className="card-tick" aria-hidden="true"><Icon name="check" size={14} /></span> : null}
        </button>
      ))}
    </div>
  );
}

function FontGrid({ fonts, value, onChange, sample }: { fonts: FontPairing[]; value: string | null; onChange: (id: string) => void; sample: string }) {
  return (
    <div className="font-grid">
      {fonts.map((f) => (
        <button
          key={f.id}
          type="button"
          aria-pressed={value === f.id}
          className={`font-card ${value === f.id ? "selected" : ""}`}
          onClick={() => onChange(f.id)}
        >
          <span className="font-sample" style={{ fontFamily: fontStack(f.heading, "sans") }}>{sample}</span>
          <span className="font-mood">{f.mood}</span>
          {value === f.id ? <span className="card-tick" aria-hidden="true"><Icon name="check" size={14} /></span> : null}
        </button>
      ))}
    </div>
  );
}
