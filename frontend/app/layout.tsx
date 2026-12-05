import type { Metadata } from "next";
import { Plus_Jakarta_Sans } from "next/font/google";
import { siteFontClasses } from "@/lib/site-fonts";
import "./globals.css";

const sans = Plus_Jakarta_Sans({ subsets: ["latin"], variable: "--font-sans", display: "swap" });

export const metadata: Metadata = {
  title: "Brightway Digital — Get your business online",
  description:
    "A professional website for your business, made simple. No design or technical skills needed.",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className={`${sans.variable} ${siteFontClasses}`} suppressHydrationWarning>
      <body>{children}</body>
    </html>
  );
}
