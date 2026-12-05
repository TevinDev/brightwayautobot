"use client";
/** Pages call this after the customer reads something, so the menu badges update straight away. */
export const NOTIFICATIONS_EVENT = "bw:notifications";

export function refreshNotifications() {
  if (typeof window !== "undefined") window.dispatchEvent(new Event(NOTIFICATIONS_EVENT));
}
