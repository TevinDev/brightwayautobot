/**
 * Remembers the plan someone picked on the pricing section, so it is still highlighted
 * on the "My plan" page after they register and confirm their email.
 */
const KEY = "bw_plan_choice";
const CODES = ["STARTER", "BUSINESS", "PROFESSIONAL", "ECOMMERCE"];

export function rememberPlanChoice(raw: string | null) {
  const code = (raw || "").toUpperCase();
  if (!CODES.includes(code) || typeof window === "undefined") return;
  try {
    window.localStorage.setItem(KEY, code);
  } catch {
    /* storage blocked: the choice is only a convenience */
  }
}

export function readPlanChoice(): string | null {
  if (typeof window === "undefined") return null;
  try {
    const code = window.localStorage.getItem(KEY);
    return code && CODES.includes(code) ? code : null;
  } catch {
    return null;
  }
}

export function clearPlanChoice() {
  try {
    window.localStorage.removeItem(KEY);
  } catch {
    /* ignore */
  }
}
