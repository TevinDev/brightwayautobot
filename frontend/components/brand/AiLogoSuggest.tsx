"use client";

import { useState } from "react";
import {
  saveAiLogo,
  saveBrandFromTemplate,
  suggestLogos,
  type Brand,
  type LogoSuggestion,
  type LogoSuggestions,
} from "@/lib/api";
import { Alert, Button } from "@/components/ui";

const EXAMPLES = ["A cooking pot with steam", "Simple and modern, just letters", "A scissors and comb, elegant"];

type Props = {
  businessId: string;
  businessName: string;
  paletteId: string | null;
  fontId: string | null;
  onSaved: (brand: Brand, detail: Record<string, unknown>) => void;
};

/**
 * Owner describes the logo they want; AI drafts options. The SVGs shown here have already been
 * checked and cleaned by the server (AiSvgValidator), and are checked again when saved.
 */
export default function AiLogoSuggest({ businessId, businessName, paletteId, fontId, onSaved }: Props) {
  const [idea, setIdea] = useState("");
  const [result, setResult] = useState<LogoSuggestions | null>(null);
  const [picked, setPicked] = useState<number | null>(null);
  const [busy, setBusy] = useState<"suggest" | "save" | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function suggest() {
    setBusy("suggest");
    setError(null);
    setPicked(null);
    try {
      setResult(await suggestLogos(businessId, { idea: idea.trim() || undefined, count: 3, paletteId, fontId }));
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't suggest logos right now.");
    } finally {
      setBusy(null);
    }
  }

  async function save(s: LogoSuggestion) {
    setBusy("save");
    setError(null);
    try {
      if (s.source === "AI") {
        onSaved(await saveAiLogo(businessId, s.svg), { ai: true, idea });
      } else if (s.templateCode && s.paletteId && s.fontId) {
        onSaved(await saveBrandFromTemplate(businessId, s.templateCode, s.paletteId, s.fontId),
          { templateCode: s.templateCode, paletteId: s.paletteId, fontId: s.fontId });
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't save that logo.");
    } finally {
      setBusy(null);
    }
  }

  const aiCount = result?.suggestions.filter((s) => s.source === "AI").length ?? 0;
  const outOfTries = result !== null && result.aiRemainingToday === 0;

  return (
    <section className="ai-logo">
      <div className="ai-logo-head">
        <span className="ai-logo-badge">AI</span>
        <div>
          <h2>Suggest logos for me</h2>
          <p>Tell us what you have in mind and we&apos;ll draft a few logos for {businessName || "your business"}.</p>
        </div>
      </div>

      <label className="field">
        <span className="field-label">What would you like your logo to show? (optional)</span>
        <textarea className="field-input" rows={2} maxLength={300} value={idea}
          placeholder="e.g. a cooking pot with steam, warm and friendly"
          onChange={(e) => setIdea(e.target.value)} />
      </label>
      <div className="ai-examples" aria-label="Ideas">
        {EXAMPLES.map((ex) => (
          <button key={ex} type="button" onClick={() => setIdea(ex)}>{ex}</button>
        ))}
      </div>

      {error ? <Alert kind="error">{error}</Alert> : null}

      <div className="panel-actions">
        <Button onClick={suggest} disabled={busy !== null}>
          {busy === "suggest" ? "Designing your logos…" : result ? "Try again" : "Suggest logos"}
        </Button>
        {result ? (
          <span className="field-help">
            {result.aiRemainingToday} AI {result.aiRemainingToday === 1 ? "try" : "tries"} left today
          </span>
        ) : null}
      </div>
      {busy === "suggest" ? <p className="field-help">This usually takes 5 to 15 seconds.</p> : null}

      {result ? (
        <>
          {aiCount === 0 ? (
            <Alert kind="info">
              {outOfTries
                ? "You've used today's AI tries. Here are designs from our templates instead. You can try AI again tomorrow."
                : "Our AI designer is busy right now, so here are designs from our templates. Try again in a minute for AI logos."}
            </Alert>
          ) : null}
          <div className="ai-results">
            {result.suggestions.map((s, i) => (
              <button
                key={i}
                type="button"
                className={`ai-option ${picked === i ? "selected" : ""}`}
                onClick={() => setPicked(i)}
                aria-pressed={picked === i}
              >
                <span className="ai-option-tag">{s.source === "AI" ? "AI design" : "Template"}</span>
                <span className="ai-option-svg" dangerouslySetInnerHTML={{ __html: s.svg }} />
              </button>
            ))}
          </div>
          <div className="panel-actions">
            <Button className="btn-lg" disabled={picked === null || busy !== null}
              onClick={() => picked !== null && save(result.suggestions[picked])}>
              {busy === "save" ? "Saving…" : picked === null ? "Pick a logo above" : "Use this logo"}
            </Button>
          </div>
        </>
      ) : null}
    </section>
  );
}
