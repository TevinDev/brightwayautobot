import { SiteFooter, SiteHeader } from "@/components/SiteChrome";
import { ThemeProvider, ThemeScript } from "@/components/ThemeProvider";

export default function PlatformLayout({ children }: { children: React.ReactNode }) {
  return (
    <ThemeProvider>
      <ThemeScript />
      <div className="shell">
        <SiteHeader />
        <main className="shell-main">{children}</main>
        <SiteFooter />
      </div>
    </ThemeProvider>
  );
}
