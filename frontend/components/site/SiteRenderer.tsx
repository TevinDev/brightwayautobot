import type { SectionView, SiteView } from "@/lib/api";

type Props = {
  site: SiteView;
  /** Returns a usable picture URL for an asset id (or undefined while loading). */
  imageUrl: (assetId: string) => string | undefined;
  /** "edit" shows placeholders for empty facts; "live" hides sections that have nothing to show. */
  mode: "edit" | "live";
};

const FALLBACK = {
  primary: "#0a4d8c",
  secondary: "#1c7ed6",
  accent: "#f5a623",
  ink: "#1a2330",
  background: "#ffffff",
};

/** South African numbers: 072 123 4567, +27721234567 and 27721234567 all become 27721234567. */
export function whatsappDigits(raw?: string | null): string | null {
  if (!raw) return null;
  let d = raw.replace(/\D/g, "");
  if (d.startsWith("0") && d.length === 10) d = "27" + d.slice(1);
  return d.length >= 11 ? d : null;
}

const DAY_RANK = ["mon", "tue", "wed", "thu", "fri", "sat", "sun", "public"];

/** Opening hours are stored as JSON, which does not keep order, so sort by weekday for display. */
export function sortHours(hours: Record<string, string> | null | undefined): [string, string][] {
  const rank = (label: string) => {
    const i = DAY_RANK.findIndex((d) => label.toLowerCase().includes(d));
    return i === -1 ? 99 : i;
  };
  return Object.entries(hours ?? {}).sort((a, b) => rank(a[0]) - rank(b[0]) || a[0].localeCompare(b[0]));
}

function str(content: Record<string, unknown>, key: string): string {
  const v = content[key];
  return typeof v === "string" ? v : "";
}

type Service = { name: string; description?: string; price?: string };

function services(content: Record<string, unknown>): Service[] {
  const items = content.items;
  if (!Array.isArray(items)) return [];
  return items.filter((i): i is Service => !!i && typeof i === "object" && typeof (i as Service).name === "string");
}

function ids(content: Record<string, unknown>): string[] {
  const v = content.imageAssetIds;
  return Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : [];
}

export default function SiteRenderer({ site, imageUrl, mode }: Props) {
  const palette = site.brand?.palette ?? FALLBACK;
  const fonts = site.brand?.fonts;
  const wa = whatsappDigits(site.business.whatsapp);
  const sections = (site.pages[0]?.sections ?? []).filter((s) => s.visible);

  const style = {
    "--ws-primary": palette.primary,
    "--ws-secondary": palette.secondary,
    "--ws-accent": palette.accent,
    "--ws-ink": palette.ink,
    "--ws-bg": palette.background,
    "--ws-heading": fonts ? `'${fonts.heading}', Georgia, serif` : "Georgia, serif",
    "--ws-body": fonts ? `'${fonts.body}', Arial, sans-serif` : "Arial, sans-serif",
  } as React.CSSProperties;

  const logo = site.brand?.logoAssetId ? imageUrl(site.brand.logoAssetId) : undefined;

  return (
    <div className="ws" style={style}>
      <header className="ws-header">
        {logo ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={logo} alt={`${site.business.name} logo`} className="ws-logo" />
        ) : (
          <span className="ws-brand">{site.business.name}</span>
        )}
        {wa ? (
          <a className="ws-btn ws-btn-small" href={`https://wa.me/${wa}`}>
            WhatsApp us
          </a>
        ) : null}
      </header>
      {sections.map((s) => (
        <Section key={s.id} section={s} site={site} imageUrl={imageUrl} mode={mode} wa={wa} />
      ))}
      <footer className="ws-footer">© {site.business.name}</footer>
    </div>
  );
}

function Section({
  section,
  site,
  imageUrl,
  mode,
  wa,
}: {
  section: SectionView;
  site: SiteView;
  imageUrl: Props["imageUrl"];
  mode: Props["mode"];
  wa: string | null;
}) {
  const c = section.content;
  const b = site.business;
  const title = str(c, "title");

  switch (section.type) {
    case "HERO": {
      const img = str(c, "imageAssetId") ? imageUrl(str(c, "imageAssetId")) : undefined;
      return (
        <section className="ws-hero" style={img ? { backgroundImage: `linear-gradient(rgba(0,0,0,.45),rgba(0,0,0,.45)), url(${img})` } : undefined}>
          <h1>{str(c, "headline") || b.name}</h1>
          {str(c, "subheadline") ? <p>{str(c, "subheadline")}</p> : null}
          {wa ? (
            <a className="ws-btn" href={`https://wa.me/${wa}`}>
              {str(c, "ctaLabel") || "Chat to us on WhatsApp"}
            </a>
          ) : null}
        </section>
      );
    }
    case "ABOUT":
      return (
        <section className="ws-section">
          {title ? <h2>{title}</h2> : null}
          <p className="ws-prose">{str(c, "body")}</p>
        </section>
      );
    case "SERVICES": {
      const list = services(c);
      if (mode === "live" && list.length === 0) return null;
      return (
        <section className="ws-section">
          {title ? <h2>{title}</h2> : null}
          <div className="ws-cards">
            {list.map((item, i) => (
              <div className="ws-card" key={i}>
                <h3>{item.name}</h3>
                {item.description ? <p>{item.description}</p> : null}
                {item.price ? <strong>{item.price}</strong> : null}
              </div>
            ))}
          </div>
        </section>
      );
    }
    case "GALLERY": {
      const pics = ids(c)
        .map((id) => ({ id, url: imageUrl(id) }))
        .filter((p) => p.url);
      if (mode === "live" && pics.length === 0) return null;
      return (
        <section className="ws-section">
          {title ? <h2>{title}</h2> : null}
          {pics.length === 0 ? <p className="ws-muted">Your pictures will show here.</p> : null}
          <div className="ws-gallery">
            {pics.map((p) => (
              // eslint-disable-next-line @next/next/no-img-element
              <img key={p.id} src={p.url} alt="" loading="lazy" />
            ))}
          </div>
        </section>
      );
    }
    case "HOURS": {
      const rows = sortHours(b.openingHours);
      if (mode === "live" && rows.length === 0) return null;
      return (
        <section className="ws-section">
          {title ? <h2>{title}</h2> : null}
          {rows.length === 0 ? (
            <p className="ws-muted">Add your opening hours under “My details”.</p>
          ) : (
            <table className="ws-hours">
              <tbody>
                {rows.map(([day, hours]) => (
                  <tr key={day}>
                    <th scope="row">{day}</th>
                    <td>{hours}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      );
    }
    case "LOCATION":
      if (mode === "live" && !b.areaServed) return null;
      return (
        <section className="ws-section">
          {title ? <h2>{title}</h2> : null}
          <p className="ws-prose">{b.areaServed || "Add where you work under “My details”."}</p>
        </section>
      );
    case "CONTACT": {
      const nothing = !b.phone && !b.email && !wa;
      if (mode === "live" && nothing) return null;
      return (
        <section className="ws-section">
          {title ? <h2>{title}</h2> : null}
          {nothing ? <p className="ws-muted">Add your contact details under “My details”.</p> : null}
          <ul className="ws-contact">
            {b.phone ? (
              <li>
                Call: <a href={`tel:${b.phone.replace(/[^\d+]/g, "")}`}>{b.phone}</a>
              </li>
            ) : null}
            {wa ? (
              <li>
                WhatsApp: <a href={`https://wa.me/${wa}`}>{b.whatsapp}</a>
              </li>
            ) : null}
            {b.email ? (
              <li>
                Email: <a href={`mailto:${b.email}`}>{b.email}</a>
              </li>
            ) : null}
          </ul>
        </section>
      );
    }
    case "WHATSAPP_CTA":
      if (mode === "live" && !wa) return null;
      return (
        <section className="ws-section ws-cta">
          {title ? <h2>{title}</h2> : null}
          {str(c, "note") ? <p>{str(c, "note")}</p> : null}
          {wa ? (
            <a className="ws-btn" href={`https://wa.me/${wa}`}>
              Open WhatsApp
            </a>
          ) : (
            <p className="ws-muted">Add your WhatsApp number under “My details”.</p>
          )}
        </section>
      );
    default:
      return null;
  }
}
