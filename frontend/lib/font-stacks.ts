// Brand font name -> CSS font-family value. The fonts themselves are loaded in lib/site-fonts.ts.
// Kept separate (no next/font import) so client components can use it freely.

const STACKS: Record<string, string> = {
  Montserrat: "var(--font-montserrat), Montserrat, Arial, sans-serif",
  "Open Sans": "var(--font-opensans), 'Open Sans', Arial, sans-serif",
  "Playfair Display": "var(--font-playfair), 'Playfair Display', Georgia, serif",
  Lato: "var(--font-lato), Lato, Arial, sans-serif",
  Poppins: "var(--font-poppins), Poppins, Verdana, sans-serif",
  Nunito: "var(--font-nunito), Nunito, Arial, sans-serif",
  "Archivo Black": "var(--font-archivo), 'Archivo Black', Impact, sans-serif",
  Roboto: "var(--font-roboto), Roboto, Arial, sans-serif",
  "Dancing Script": "var(--font-dancing), 'Dancing Script', cursive",
  Quicksand: "var(--font-quicksand), Quicksand, Arial, sans-serif",
};

export function fontStack(name: string | undefined, fallback: "serif" | "sans"): string {
  if (name && STACKS[name]) return STACKS[name];
  return fallback === "serif" ? "Georgia, serif" : "Arial, sans-serif";
}
