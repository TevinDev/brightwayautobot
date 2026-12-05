// What makes each website look different. Colours and fonts come from the owner's brand; this decides
// layout and feel. The CSS for each choice lives in site.css.

export type HeroStyle =
  | "split" // text left, picture right
  | "split-flip" // picture left, text right
  | "overlay" // full-width picture, text on the left
  | "overlay-center" // full-width picture, text centred
  | "centered" // big centred headline with the picture below
  | "spotlight"; // dark hero with a soft glow and a glass card of real business facts

export type ServicesStyle =
  | "cards" // soft cards
  | "numbered" // numbered feature cards
  | "tiles" // large colour tiles
  | "menu"; // price-list rows (menu, treatments)

export type Look = {
  hero: HeroStyle;
  services: ServicesStyle;
  /** Menu label for the services section. */
  servicesLabel: string;
  /** Dark theme (premium agency look). */
  dark?: boolean;
  /** A default picture for the about section exists in /public/stock. */
  aboutPicture: boolean;
};

export const LOOKS: Record<string, Look> = {
  "service-business": { hero: "overlay", services: "numbered", servicesLabel: "Services", aboutPicture: true },
  "salon-beauty": { hero: "split", services: "cards", servicesLabel: "Services", aboutPicture: true },
  restaurant: { hero: "overlay-center", services: "menu", servicesLabel: "Menu", aboutPicture: true },
  "retail-clothing": { hero: "split-flip", services: "tiles", servicesLabel: "Collections", aboutPicture: true },
  "professional-services": { hero: "split", services: "numbered", servicesLabel: "Services", aboutPicture: true },
  "startup-corporate": { hero: "spotlight", services: "cards", servicesLabel: "What we do", aboutPicture: true },
  "studio-showcase": { hero: "overlay-center", services: "tiles", servicesLabel: "Services", aboutPicture: false },
  "boutique-luxe": { hero: "split-flip", services: "menu", servicesLabel: "Services", aboutPicture: false },
  "impact-agency": { hero: "spotlight", services: "numbered", servicesLabel: "What we do", dark: true, aboutPicture: false },
};

const DEFAULT_LOOK: Look = { hero: "overlay", services: "cards", servicesLabel: "Services", aboutPicture: false };

export function lookFor(code?: string | null): Look {
  return (code && LOOKS[code]) || DEFAULT_LOOK;
}

/** Default pictures shipped with each look (see public/stock/CREDITS.md). Owners can replace them. */
export function stockHero(code?: string | null): string | undefined {
  return code && LOOKS[code] ? `/stock/${code}-hero.jpg` : undefined;
}

export function stockAbout(code?: string | null): string | undefined {
  return code && LOOKS[code]?.aboutPicture ? `/stock/${code}-about.jpg` : undefined;
}

/** "#rrggbb" -> black or white, whichever is easier to read on it. */
export function readableOn(hex: string): string {
  const m = /^#?([0-9a-f]{6})$/i.exec(hex.trim());
  if (!m) return "#111111";
  const n = parseInt(m[1], 16);
  const lin = (v: number) => {
    const s = v / 255;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  };
  const lum = 0.2126 * lin((n >> 16) & 255) + 0.7152 * lin((n >> 8) & 255) + 0.0722 * lin(n & 255);
  const contrastWhite = 1.05 / (lum + 0.05);
  const contrastBlack = (lum + 0.05) / 0.05;
  return contrastWhite >= contrastBlack ? "#ffffff" : "#111111";
}
