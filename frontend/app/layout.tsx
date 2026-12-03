import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Brightway Digital — Get your business online",
  description:
    "A professional website for your business, made simple. No design or technical skills needed.",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
