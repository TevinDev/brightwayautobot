// Which of the account's websites the owner pages are working on. Remembered in this browser only.

const KEY = "bw-active-business";

/** The website the owner last chose, or the first one. Falls back safely if the saved one is gone. */
export function pickBusiness<T extends { id: string }>(list: T[]): T | undefined {
  if (typeof window === "undefined") return list[0];
  let saved: string | null = null;
  try {
    saved = window.localStorage.getItem(KEY);
  } catch {
    /* storage blocked: use the first website */
  }
  return list.find((b) => b.id === saved) ?? list[0];
}

export function setActiveBusiness(id: string) {
  try {
    window.localStorage.setItem(KEY, id);
  } catch {
    /* storage blocked */
  }
}
