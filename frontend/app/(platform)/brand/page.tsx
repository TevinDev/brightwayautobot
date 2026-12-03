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
  logoUrl,
  type Palette,
  type FontPairing,
  type LogoTemplateInfo,
  type Brand,
} from "@/lib/api";
import { Alert, Button, Card, Stepper } from "@/components/ui";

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

export default function BrandPage() {
  const router = useRouter();
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [businessName, setBusinessName] = useState("");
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

  useEffect(() => {
    (async () => {
      const me = await getMe();
      const id = me.businesses[0]?.id;
      if (!id) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(id);
      setBusinessName(me.businesses[0].name);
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
        setMode("saved");
        setVersions(await getBrandVersions(id));
      } catch {
        /* no brand yet */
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
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't save your look.");
    } finally {
      setBusy(false);
    }
  }

  async function doRevert(version: number) {
    if (!businessId) return;
    setBusy(true);
    try {
      setBrand(await revertBrand(businessId, version));
      setVersions(await getBrandVersions(businessId));
    } finally {
      setBusy(false);
    }
  }

  // small helper for the base URL in onboarding step calls

  const brandSteps = ["Your business", "Your logo", "Your look", "Your plan"];

  return (
    <div className="container">
      <Stepper current={1} steps={brandSteps} />
      {error ? <Alert kind="error">{error}</Alert> : null}
      {saved ? <Alert kind="success">Saved! Your brand is safe — you can change it any time.</Alert> : null}

      {mode === "choose" && (
        <Card>
          <h2>Do you already have a logo?</h2>
          <div style={{ display: "grid", gap: 16, gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))", marginTop: 16 }}>
            <button className="card btn-secondary" style={{ cursor: "pointer" }} onClick={() => setMode("create")}>
              <h3>Create one for me</h3>
              <p>We&apos;ll design it from your business name and type of business. Free with your plan.</p>
            </button>
            <label className="card" style={{ cursor: "pointer", textAlign: "left" }}>
              <h3>I have a logo</h3>
              <p>Upload your image (PNG, JPG, WEBP or SVG, up to 5MB).</p>
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp,image/svg+xml"
                style={{ display: "none" }}
                onChange={(e) => {
                  const f = e.target.files?.[0];
                  if (f) onUpload(f);
                }}
              />
              <span className="btn btn-secondary">Choose my image</span>
            </label>
          </div>
        </Card>
      )}

      {mode === "create" && (
        <Card>
          <h2>Let&apos;s design your logo</h2>
          <p style={{ color: "var(--ink-soft)" }}>Pick a design, colours and lettering. Your logo updates instantly.</p>

          <h3 style={{ marginTop: 24 }}>1. Choose a design</h3>
          <div className="template-grid">
            {templates.map((t) => (
              <button
                key={t.code}
                className={`template-card ${templateCode === t.code ? "selected" : ""}`}
                onClick={() => setTemplateCode(t.code)}
              >
                {t.name}
              </button>
            ))}
          </div>

          <h3>2. Choose your colours</h3>
          <div className="palette-grid">
            {palettes.map((p) => (
              <button
                key={p.id}
                className={`palette-card ${paletteId === p.id ? "selected" : ""}`}
                onClick={() => setPaletteId(p.id)}
                title={p.name}
              >
                <span className="swatch" style={{ background: p.primary }} />
                <span className="swatch" style={{ background: p.secondary }} />
                <span className="swatch" style={{ background: p.accent }} />
                <span className="palette-name">{p.name}</span>
              </button>
            ))}
          </div>

          <h3>3. Choose your lettering</h3>
          <div className="font-grid">
            {fonts.map((f) => (
              <button
                key={f.id}
                className={`font-card ${fontId === f.id ? "selected" : ""}`}
                onClick={() => setFontId(f.id)}
              >
                <span style={{ fontFamily: f.heading }}>{businessName || "Your business"}</span>
                <span style={{ fontSize: "0.8rem", color: "var(--ink-soft)" }}>{f.mood}</span>
              </button>
            ))}
          </div>

          <h3>Preview</h3>
          <div
            className="logo-preview"
            dangerouslySetInnerHTML={{ __html: previewSvg || "" }}
            aria-label={`${businessName} logo preview`}
          />

          <Button className="btn-lg" onClick={saveBrand} disabled={busy || !previewSvg}>
            {busy ? "Saving…" : "Save my brand"}
          </Button>
        </Card>
      )}

      {mode === "saved" && brand && businessId && (
        <>
          <Card>
            <h2>Your brand</h2>
            <img
              src={logoUrl(businessId)}
              alt={`${businessName} logo`}
              style={{ maxWidth: "100%", height: "auto", borderRadius: "var(--radius)", background: "#fff", padding: 12 }}
            />
            <div style={{ display: "flex", gap: 12, marginTop: 16, flexWrap: "wrap" }}>
              <a className="btn btn-secondary" href={logoUrl(businessId, "png")} download={`${businessName}-logo.png`} style={{ textDecoration: "none" }}>
                Download PNG
              </a>
              <a className="btn btn-secondary" href={logoUrl(businessId, "svg")} download={`${businessName}-logo.svg`} style={{ textDecoration: "none" }}>
                Download SVG
              </a>
              <Button variant="secondary" onClick={() => setMode("create")}>
                Change my logo
              </Button>
              <Button variant="ghost" onClick={() => changeLook()} disabled={busy}>
                Update colours &amp; lettering
              </Button>
            </div>
          </Card>

          {versions.length > 1 && (
            <Card>
              <h3>Saved versions</h3>
              <p style={{ color: "var(--ink-soft)" }}>You can always go back to an earlier look.</p>
              <ul style={{ listStyle: "none", padding: 0 }}>
                {versions.map((v) => (
                  <li key={v.version} style={{ display: "flex", justifyContent: "space-between", padding: "8px 0", borderBottom: "1px solid var(--line)" }}>
                    <span>Version {v.version}</span>
                    <Button variant="ghost" onClick={() => doRevert(v.version)} disabled={busy || v.version === brand.version}>
                      {v.version === brand.version ? "Current" : "Go back to this"}
                    </Button>
                  </li>
                ))}
              </ul>
            </Card>
          )}

          <Card>
            <h3>What&apos;s next?</h3>
            <p>Your logo and colours will flow into your website automatically when we build it together in the next step.</p>
            <Button onClick={() => router.push("/onboarding")}>Continue setup</Button>
          </Card>
        </>
      )}
    </div>
  );
}
