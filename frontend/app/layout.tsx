import type { Metadata } from "next";
import Link from "next/link";
import "./globals.css";

export const metadata: Metadata = {
  title: "Brightway Digital — Get your business online",
  description:
    "A professional website for your business, made simple. No design or technical skills needed.",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <body>
        <header className="site-header">
          <Link href="/" className="logo">
            Brightway<span>Digital</span>
          </Link>
          <nav style={{ display: "flex", gap: 16, alignItems: "center" }}>
            <Link href="/login">Log in</Link>
            <Link href="/register" className="btn btn-primary" style={{ textDecoration: "none" }}>
              Start my website
            </Link>
          </nav>
        </header>
        <main>{children}</main>
        <footer
          style={{
            borderTop: "1px solid var(--line)",
            marginTop: 64,
            padding: "24px 20px",
            color: "var(--ink-soft)",
            textAlign: "center",
          }}
        >
          Brightway Digital · A professional website for every South African business
        </footer>
      </body>
    </html>
  );
}
