"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { Icon } from "@/components/icons";

type Theme = "light" | "dark";

const KEY = "bw-theme";
const Ctx = createContext<{ theme: Theme; toggle: () => void } | null>(null);

/** The saved choice, or else the device's setting. */
function preferred(): Theme {
  try {
    const saved = localStorage.getItem(KEY);
    if (saved === "light" || saved === "dark") return saved;
  } catch {
    /* storage blocked: follow the device */
  }
  return window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

/**
 * Runs before the page is painted, so a dark-mode visitor never sees a white flash.
 * Rendered by the app layout only: customer websites never get a theme.
 */
export function ThemeScript() {
  const code = `try{var t=localStorage.getItem("${KEY}");if(t!=="light"&&t!=="dark"){t=matchMedia("(prefers-color-scheme: dark)").matches?"dark":"light"}document.documentElement.dataset.theme=t}catch(e){}`;
  return <script dangerouslySetInnerHTML={{ __html: code }} />;
}

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [theme, setTheme] = useState<Theme>("light");

  useEffect(() => {
    const root = document.documentElement;
    const apply = (t: Theme) => {
      root.dataset.theme = t;
      setTheme(t);
    };
    apply(preferred());
    // With no saved choice, follow the device if it switches (for example at sunset).
    const media = window.matchMedia("(prefers-color-scheme: dark)");
    const onChange = () => {
      let saved: string | null = null;
      try {
        saved = localStorage.getItem(KEY);
      } catch {
        /* ignore */
      }
      if (saved !== "light" && saved !== "dark") apply(media.matches ? "dark" : "light");
    };
    media.addEventListener("change", onChange);
    return () => {
      media.removeEventListener("change", onChange);
      delete root.dataset.theme; // leaving the app (for example to a customer website) restores the light default
    };
  }, []);

  const toggle = useCallback(() => {
    setTheme((current) => {
      const next: Theme = current === "dark" ? "light" : "dark";
      document.documentElement.dataset.theme = next;
      try {
        localStorage.setItem(KEY, next);
      } catch {
        /* the choice still applies until the page is closed */
      }
      return next;
    });
  }, []);

  const value = useMemo(() => ({ theme, toggle }), [theme, toggle]);
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

/** Sun/moon button. With `withLabel` it also says what it does, for the side menu. */
export function ThemeToggle({ withLabel = false }: { withLabel?: boolean }) {
  const ctx = useContext(Ctx);
  if (!ctx) return null;
  const dark = ctx.theme === "dark";
  const action = dark ? "Switch to light mode" : "Switch to dark mode";
  if (withLabel) {
    return (
      <button type="button" className="btn btn-ghost app-logout" onClick={ctx.toggle} aria-label={action}>
        <Icon name={dark ? "sun" : "moon"} size={18} />
        {dark ? "Light mode" : "Dark mode"}
      </button>
    );
  }
  return (
    <button type="button" className="theme-toggle" onClick={ctx.toggle} aria-label={action} title={action}>
      <Icon name={dark ? "sun" : "moon"} size={20} />
    </button>
  );
}
