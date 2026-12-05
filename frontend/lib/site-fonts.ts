// The ten fonts a customer website can use (see BrandCatalogue.FONT_PAIRINGS on the backend).
// next/font downloads them from Google at build time and serves them from our own server, so visitors'
// browsers make no request to Google. preload is off: a font is only fetched by pages that use it.
// next/font needs every option written out as a literal, so there is no shared options object here.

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

const montserrat = Montserrat({ subsets: ["latin"], display: "swap", preload: false, variable: "--font-montserrat" });
const openSans = Open_Sans({ subsets: ["latin"], display: "swap", preload: false, variable: "--font-opensans" });
const playfair = Playfair_Display({ subsets: ["latin"], display: "swap", preload: false, variable: "--font-playfair" });
const lato = Lato({
  subsets: ["latin"], display: "swap", preload: false, weight: ["400", "700", "900"], variable: "--font-lato",
});
const poppins = Poppins({
  subsets: ["latin"], display: "swap", preload: false, weight: ["400", "500", "600", "700"], variable: "--font-poppins",
});
const nunito = Nunito({ subsets: ["latin"], display: "swap", preload: false, variable: "--font-nunito" });
const archivo = Archivo_Black({
  subsets: ["latin"], display: "swap", preload: false, weight: "400", variable: "--font-archivo",
});
const roboto = Roboto({
  subsets: ["latin"], display: "swap", preload: false, weight: ["400", "500", "700"], variable: "--font-roboto",
});
const dancing = Dancing_Script({ subsets: ["latin"], display: "swap", preload: false, variable: "--font-dancing" });
const quicksand = Quicksand({ subsets: ["latin"], display: "swap", preload: false, variable: "--font-quicksand" });

/** Put on <html> so every font's CSS variable exists. */
export const siteFontClasses = [
  montserrat, openSans, playfair, lato, poppins, nunito, archivo, roboto, dancing, quicksand,
]
  .map((f) => f.variable)
  .join(" ");
