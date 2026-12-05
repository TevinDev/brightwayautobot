"use client";
import { useEffect } from "react";

/**
 * Tawk.to live chat for signed-in customers. Turned on by setting NEXT_PUBLIC_TAWK_PROPERTY_ID and
 * NEXT_PUBLIC_TAWK_WIDGET_ID at build time (Tawk dashboard > Administration > Chat Widget > Direct Chat Link:
 * https://tawk.to/chat/{propertyId}/{widgetId}). Nothing loads while they are empty.
 */
const PROPERTY = (process.env.NEXT_PUBLIC_TAWK_PROPERTY_ID || "").trim();
const WIDGET = (process.env.NEXT_PUBLIC_TAWK_WIDGET_ID || "").trim();
const SAFE = /^[A-Za-z0-9]+$/;

type TawkApi = {
  maximize?: () => void;
  setAttributes?: (attrs: Record<string, string>, cb?: (err?: unknown) => void) => void;
  onLoad?: () => void;
  visitor?: { name?: string; email?: string };
};

declare global {
  interface Window {
    Tawk_API?: TawkApi;
    Tawk_LoadStart?: Date;
  }
}

export function liveChatConfigured(): boolean {
  return SAFE.test(PROPERTY) && SAFE.test(WIDGET);
}

export function openLiveChat() {
  window.Tawk_API?.maximize?.();
}

/** Loads the chat bubble once. Name and email prefill the chat so the team knows who is asking. */
export default function LiveChat({ name, email }: { name?: string; email?: string }) {
  useEffect(() => {
    if (!liveChatConfigured() || document.getElementById("tawk-script")) return;
    window.Tawk_API = window.Tawk_API || {};
    if (name || email) window.Tawk_API.visitor = { name, email };
    window.Tawk_LoadStart = new Date();
    const s = document.createElement("script");
    s.id = "tawk-script";
    s.async = true;
    s.src = `https://embed.tawk.to/${PROPERTY}/${WIDGET}`;
    s.charset = "UTF-8";
    s.setAttribute("crossorigin", "*");
    document.body.appendChild(s);
  }, [name, email]);
  return null;
}
