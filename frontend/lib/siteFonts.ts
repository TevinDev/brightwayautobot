import {
  Archivo_Black,
  Dancing_Script,
  Lato,
  Montserrat,
  Nunito,
  Open_Sans,
  Playfair_Display,
  Poppins,
  Quicksand,
  Roboto,
} from "next/font/google";

/**
 * Fonts used by the brand font pairings (see BrandCatalogue on the backend).
 * next/font self-hosts them at build time, so customer sites load them from our own domain
 * with no request to Google. Without this, every site silently falls back to Georgia/Arial.
 */
const opts = { subsets: ["latin" as const], display: "swap" as const };

const montserrat = Montserrat({ ...opts, variable: "--f-montserrat" });
const openSans = Open_Sans({ ...opts, variable: "--f-open-sans" });
const playfair = Playfair_Display({ ...opts, variable: "--f-playfair-display" });
const lato = Lato({ ...opts, weight: ["400", "700", "900"], variable: "--f-lato" });
const poppins = Poppins({ ...opts, weight: ["400", "500", "600", "700", "800"], variable: "--f-poppins" });
const nunito = Nunito({ ...opts, variable: "--f-nunito" });
const archivoBlack = Archivo_Black({ ...opts, weight: "400", variable: "--f-archivo-black" });
const roboto = Roboto({ ...opts, weight: ["400", "500", "700"], variable: "--f-roboto" });
const dancing = Dancing_Script({ ...opts, variable: "--f-dancing-script" });
const quicksand = Quicksand({ ...opts, variable: "--f-quicksand" });

/** Class names that define every font variable. Put on the root of a rendered site. */
export const SITE_FONT_CLASSES = [
  montserrat, openSans, playfair, lato, poppins, nunito, archivoBlack, roboto, dancing, quicksand,
]
  .map((f) => f.variable)
  .join(" ");

const SERIF = new Set(["Playfair Display"]);
const CURSIVE = new Set(["Dancing Script"]);

/** CSS font-family value for a brand font name, with a sensible fallback if it is unknown. */
export function siteFontFamily(name: string | undefined, kind: "heading" | "body"): string {
  const fallback = kind === "heading" ? "Georgia, serif" : "Arial, sans-serif";
  if (!name) return fallback;
  const variable = `--f-${name.toLowerCase().replace(/\s+/g, "-")}`;
  const generic = CURSIVE.has(name) ? "cursive" : SERIF.has(name) ? "Georgia, serif" : "Arial, sans-serif";
  return `var(${variable}), '${name}', ${generic}`;
}
