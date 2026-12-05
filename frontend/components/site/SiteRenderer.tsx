import type { ReactNode } from "react";
import type { SectionView, SiteView } from "@/lib/api";
import { fontStack } from "@/lib/font-stacks";
import { lookFor, readableOn, stockAbout, stockHero, type Look } from "./looks";
import ContactForm from "./ContactForm";
import "./site.css";

type Props = {
  site: SiteView;
  /** Returns a usable picture URL for an asset id (or undefined while loading). */
  imageUrl: (assetId: string) => string | undefined;
  /** "edit" shows placeholders for empty facts; "live" hides sections that have nothing to show. */
  mode: "edit" | "live";
  /** Link to the online shop, when it is open. */
  shopHref?: string;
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
type Review = { quote: string; name?: string };
type Question = { question: string; answer: string };

function listOf<T>(content: Record<string, unknown>, key: string, ok: (x: T) => boolean): T[] {
  const items = content[key];
  return Array.isArray(items) ? (items as T[]).filter((i) => !!i && typeof i === "object" && ok(i)) : [];
}
/** Starter copy from SiteDefaults.java. Visitors must never see it, so the live site skips it. */
const PLACEHOLDERS = new Set([
  "your first service",
  "another service",
  "describe what the customer gets.",
  "add a short description and an optional price.",
  "a happy customer",
  "another customer",
  "add a short, honest review from one of your customers here.",
  "reviews build trust. ask your best customers if you may share their words.",
  "tell customers the areas you serve and how long you usually take.",
  "tell your customers who you are and what makes you different.",
  "add your own number",
  "first step",
  "second step",
  "third step",
  "explain what happens first.",
  "explain what happens next.",
  "explain how the job is finished.",
  "a reason to choose you",
  "another reason",
  "one more reason",
  "say what makes your business different.",
]);
const isPlaceholder = (...texts: (string | undefined)[]) =>
  texts.some((t) => typeof t === "string" && PLACEHOLDERS.has(t.trim().toLowerCase()));

const services = (c: Record<string, unknown>, live = false) =>
  listOf<Service>(c, "items", (i) => typeof i.name === "string" && !(live && isPlaceholder(i.name, i.description)));
const reviews = (c: Record<string, unknown>, live = false) =>
  listOf<Review>(c, "items", (i) => typeof i.quote === "string" && !(live && isPlaceholder(i.quote, i.name)));
const questions = (c: Record<string, unknown>, live = false) =>
  listOf<Question>(
    c,
    "items",
    (i) => typeof i.question === "string" && typeof i.answer === "string" && !(live && isPlaceholder(i.answer)),
  );

type Stat = { value: string; label: string };
type Titled = { title: string; description?: string };
const stats = (c: Record<string, unknown>, live = false) =>
  listOf<Stat>(
    c,
    "items",
    (i) => typeof i.value === "string" && typeof i.label === "string" && !(live && isPlaceholder(i.label)),
  );
const titled = (c: Record<string, unknown>, live = false) =>
  listOf<Titled>(c, "items", (i) => typeof i.title === "string" && !(live && isPlaceholder(i.title, i.description)));

function ids(content: Record<string, unknown>): string[] {
  const v = content.imageAssetIds;
  return Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : [];
}

/** Brand colours and fonts as CSS variables for a customer website (also used by its shop pages). */
export function siteStyle(site: SiteView): React.CSSProperties {
  const palette = site.brand?.palette ?? FALLBACK;
  const fonts = site.brand?.fonts;
  const dark = !!lookFor(site.template?.code).dark;
  return {
    "--ws-primary": palette.primary,
    "--ws-secondary": palette.secondary,
    "--ws-accent": palette.accent,
    "--ws-ink": dark ? "#eef1f4" : palette.ink,
    "--ws-bg": dark ? "#0f1318" : palette.background,
    "--ws-surface": dark ? "#171c23" : "#ffffff",
    "--ws-line": dark ? "rgba(255,255,255,.12)" : "rgba(0,0,0,.09)",
    // Colour for headings and links: the brand colour, or the accent where the background is dark.
    "--ws-hl": dark ? palette.accent : palette.primary,
    "--ws-on-primary": readableOn(palette.primary),
    "--ws-on-accent": readableOn(palette.accent),
    "--ws-heading": fontStack(fonts?.heading, "serif"),
    "--ws-body": fontStack(fonts?.body, "sans"),
  } as React.CSSProperties;
}

/** A picture. Plain <img>: sources are the owner's private uploads or our own stock folder. */
function Pic({ src, alt = "", className }: { src: string; alt?: string; className?: string }) {
  // eslint-disable-next-line @next/next/no-img-element
  return <img src={src} alt={alt} className={className} loading="lazy" decoding="async" />;
}

export type NavLink = { label: string; href: string };

/** The customer website's top bar: logo (linking home), page links, optional shop link and WhatsApp button. */
export function WebsiteHeader({ site, imageUrl, homeHref, shopHref, links, live, extra }: {
  site: SiteView;
  imageUrl: Props["imageUrl"];
  homeHref?: string;
  shopHref?: string;
  links?: NavLink[];
  /** Links only work on the live site; in the editor and previews they are plain text. */
  live?: boolean;
  extra?: ReactNode;
}) {
  const wa = whatsappDigits(site.business.whatsapp);
  const logo = site.brand?.logoAssetId ? imageUrl(site.brand.logoAssetId) : undefined;
  const brand = logo ? (
    <Pic src={logo} alt={`${site.business.name} logo`} className="ws-logo" />
  ) : (
    <span className="ws-brand">{site.business.name}</span>
  );
  const items = links ?? [];
  const linkEl = (l: NavLink) => (live ? <a key={l.href} href={l.href}>{l.label}</a> : <span key={l.href}>{l.label}</span>);
  return (
    <header className="ws-header">
      {homeHref !== undefined ? <a href={homeHref || "/"} className="ws-home">{brand}</a> : brand}
      <nav className="ws-nav" aria-label="Main">
        {items.length > 0 ? <div className="ws-links">{items.map(linkEl)}</div> : null}
        {shopHref ? <a href={shopHref} className="ws-nav-link">Shop</a> : null}
        {extra}
        {wa ? (
          <a className="ws-btn ws-btn-small" href={`https://wa.me/${wa}`}>
            WhatsApp us
          </a>
        ) : null}
        {items.length > 0 ? (
          <details className="ws-menu">
            <summary>Menu</summary>
            <div className="ws-menu-panel">{items.map(linkEl)}</div>
          </details>
        ) : null}
      </nav>
    </header>
  );
}

const INFO = new Set(["HOURS", "LOCATION", "CONTACT"]);

/** Whether a section has anything to show. Empty sections are left out of the live website. */
function hasContent(s: SectionView, site: SiteView, imageUrl: Props["imageUrl"]): boolean {
  const c = s.content;
  const b = site.business;
  switch (s.type) {
    case "SERVICES": return services(c, true).length > 0;
    case "GALLERY": return ids(c).some((id) => imageUrl(id));
    case "HOURS": return sortHours(b.openingHours).length > 0;
    case "LOCATION": return !!b.areaServed;
    case "CONTACT": return true; // the message form is always worth showing
    case "WHATSAPP_CTA": return !!whatsappDigits(b.whatsapp);
    case "TESTIMONIALS": return reviews(c, true).length > 0;
    case "FAQ": return questions(c, true).length > 0;
    case "STATS": return stats(c, true).length > 0;
    case "PROCESS":
    case "WHY_US": return titled(c, true).length > 0;
    case "ABOUT": return !isPlaceholder(str(c, "body"));
    default: return true;
  }
}

function navLinks(sections: SectionView[], look: Look): NavLink[] {
  const out: NavLink[] = [];
  const add = (label: string, id: string) => out.some((l) => l.href === `#${id}`) || out.push({ label, href: `#${id}` });
  for (const s of sections) {
    if (s.type === "ABOUT") add("About", "about");
    else if (s.type === "SERVICES") add(look.servicesLabel, "services");
    else if (s.type === "PROCESS") add("How we work", "process");
    else if (s.type === "WHY_US") add("Why us", "why");
    else if (s.type === "GALLERY") add("Gallery", "gallery");
    else if (s.type === "TESTIMONIALS") add("Reviews", "reviews");
    else if (s.type === "FAQ") add("FAQ", "faq");
    else if (INFO.has(s.type)) add("Contact", "contact");
  }
  return out.slice(0, 5);
}

export default function SiteRenderer({ site, imageUrl, mode, shopHref }: Props) {
  const code = site.template?.code;
  const look = lookFor(code);
  const wa = whatsappDigits(site.business.whatsapp);
  const all = (site.pages[0]?.sections ?? []).filter((s) => s.visible);
  const sections = mode === "live" ? all.filter((s) => hasContent(s, site, imageUrl)) : all;
  const links = navLinks(sections, look);

  const body: ReactNode[] = [];
  for (let i = 0; i < sections.length; ) {
    const s = sections[i];
    if (INFO.has(s.type)) {
      const run: SectionView[] = [];
      while (i < sections.length && INFO.has(sections[i].type)) run.push(sections[i++]);
      body.push(
        <section className="ws-info" id="contact" key={run[0].id}>
          <div className="ws-info-wrap">
            <header className="ws-section-head">
              <span className="ws-eyebrow">Visit us</span>
              <h2>Get in touch</h2>
            </header>
            <div className="ws-info-grid">
              {run.map((r) => (
                <InfoCard key={r.id} section={r} site={site} wa={wa} mode={mode} />
              ))}
            </div>
          </div>
        </section>,
      );
      continue;
    }
    body.push(<Section key={s.id} section={s} site={site} imageUrl={imageUrl} mode={mode} wa={wa} look={look} />);
    i++;
  }

  return (
    <div className="ws" style={siteStyle(site)} data-look={code ?? "default"} data-mode={mode}>
      <div className="ws-c">
        <WebsiteHeader site={site} imageUrl={imageUrl} shopHref={shopHref} links={links} live={mode === "live"} />
        {shopHref && mode === "live" ? (
          <section className="ws-shop-banner">
            <div>
              <strong>Order online</strong>
              <span>Browse our products and order in a few taps.</span>
            </div>
            <a className="ws-btn" href={shopHref}>Shop now</a>
          </section>
        ) : null}
        {body}
        <SiteFooter site={site} wa={wa} />
      </div>
    </div>
  );
}

function SiteFooter({ site, wa }: { site: SiteView; wa: string | null }) {
  const b = site.business;
  const about = b.description ? (b.description.length > 160 ? b.description.slice(0, 157) + "…" : b.description) : null;
  const hours = sortHours(b.openingHours).slice(0, 3);
  return (
    <footer className="ws-footer">
      <div className="ws-footer-grid">
        <div>
          <h3>{b.name}</h3>
          {about ? <p>{about}</p> : null}
        </div>
        {b.phone || wa || b.email ? (
          <div>
            <h4>Contact</h4>
            <ul>
              {b.phone ? <li><a href={`tel:${b.phone.replace(/[^\d+]/g, "")}`}>{b.phone}</a></li> : null}
              {wa ? <li><a href={`https://wa.me/${wa}`}>WhatsApp {b.whatsapp}</a></li> : null}
              {b.email ? <li><a href={`mailto:${b.email}`}>{b.email}</a></li> : null}
            </ul>
          </div>
        ) : null}
        {b.areaServed || hours.length > 0 ? (
          <div>
            <h4>Find us</h4>
            <ul>
              {b.areaServed ? <li>{b.areaServed}</li> : null}
              {hours.map(([day, h]) => <li key={day}>{day}: {h}</li>)}
            </ul>
          </div>
        ) : null}
      </div>
      <p className="ws-footer-copy">© {new Date().getFullYear()} {b.name}</p>
    </footer>
  );
}

function Head({ eyebrow, title, intro }: { eyebrow: string; title?: string; intro?: string }) {
  return (
    <header className="ws-section-head">
      <span className="ws-eyebrow">{eyebrow}</span>
      {title ? <h2>{title}</h2> : null}
      {intro ? <p className="ws-intro">{intro}</p> : null}
    </header>
  );
}

function Section({ section, site, imageUrl, mode, wa, look }: {
  section: SectionView;
  site: SiteView;
  imageUrl: Props["imageUrl"];
  mode: Props["mode"];
  wa: string | null;
  look: Look;
}) {
  const c = section.content;
  const b = site.business;
  const code = site.template?.code;
  const title = str(c, "title");

  switch (section.type) {
    case "HERO": {
      const own = str(c, "imageAssetId") ? imageUrl(str(c, "imageAssetId")) : undefined;
      const img = own ?? stockHero(code);
      const overlay = look.hero.startsWith("overlay");
      const spotlight = look.hero === "spotlight";
      const cta = str(c, "ctaLabel") || "Chat to us on WhatsApp";
      if (spotlight) {
        const svc = (site.pages[0]?.sections ?? []).find((x) => x.type === "SERVICES");
        const chips = svc ? services(svc.content, mode === "live").slice(0, 6) : [];
        return (
          <section className="ws-hero ws-hero-spotlight" id="top">
            <span className="ws-orb ws-orb-1" aria-hidden="true" />
            <span className="ws-orb ws-orb-2" aria-hidden="true" />
            <div className="ws-hero-inner">
              <div className="ws-hero-text">
                {b.areaServed ? (
                  <span className="ws-eyebrow"><i className="ws-dot" aria-hidden="true" />{b.areaServed}</span>
                ) : null}
                <h1>{str(c, "headline") || b.name}</h1>
                {str(c, "subheadline") ? <p>{str(c, "subheadline")}</p> : null}
                <div className="ws-hero-actions">
                  {wa ? (
                    <a className="ws-btn" href={`https://wa.me/${wa}`}>{cta}</a>
                  ) : mode === "edit" ? (
                    <span className="ws-btn">{cta}</span>
                  ) : null}
                  {b.phone ? (
                    <a className="ws-btn ws-btn-outline" href={`tel:${b.phone.replace(/[^\d+]/g, "")}`}>Call {b.phone}</a>
                  ) : null}
                </div>
              </div>
              {own ? (
                <Pic src={own} className="ws-hero-pic" />
              ) : (
                <div className="ws-glass" aria-label={`About ${b.name}`}>
                  <div className="ws-glass-bar" aria-hidden="true"><i /><i /><i /></div>
                  <strong className="ws-glass-name">{b.name}</strong>
                  {b.areaServed ? <span className="ws-glass-line">{b.areaServed}</span> : null}
                  {chips.length > 0 ? (
                    <ul className="ws-glass-tags">
                      {chips.map((s, i) => <li key={i}>{s.name}</li>)}
                    </ul>
                  ) : null}
                  {b.phone || wa ? (
                    <span className="ws-glass-line ws-glass-contact">{b.phone ?? b.whatsapp}</span>
                  ) : null}
                </div>
              )}
            </div>
          </section>
        );
      }
      return (
        <section className={`ws-hero ws-hero-${look.hero}`} id="top">
          {overlay && img ? <div className="ws-hero-bg" style={{ backgroundImage: `url(${img})` }} /> : null}
          <div className="ws-hero-inner">
            <div className="ws-hero-text">
              {b.areaServed ? <span className="ws-eyebrow">{b.areaServed}</span> : null}
              <h1>{str(c, "headline") || b.name}</h1>
              {str(c, "subheadline") ? <p>{str(c, "subheadline")}</p> : null}
              <div className="ws-hero-actions">
                {wa ? (
                  <a className="ws-btn" href={`https://wa.me/${wa}`}>{cta}</a>
                ) : mode === "edit" ? (
                  <span className="ws-btn">{cta}</span>
                ) : null}
                {b.phone ? (
                  <a className="ws-btn ws-btn-outline" href={`tel:${b.phone.replace(/[^\d+]/g, "")}`}>Call {b.phone}</a>
                ) : null}
              </div>
            </div>
            {!overlay && img ? <Pic src={img} className="ws-hero-pic" /> : null}
          </div>
        </section>
      );
    }
    case "ABOUT": {
      const pic = stockAbout(code);
      return (
        <section className={`ws-section ws-about ${pic ? "has-pic" : ""}`} id="about">
          {pic ? <Pic src={pic} className="ws-about-pic" /> : null}
          <div className="ws-about-text">
            <Head eyebrow="About us" title={title} />
            <p className="ws-prose">{str(c, "body")}</p>
          </div>
        </section>
      );
    }
    case "SERVICES": {
      const list = services(c, mode === "live");
      return (
        <section className="ws-section ws-services" id="services" data-style={look.services}>
          <Head eyebrow={look.servicesLabel} title={title} />
          {look.services === "menu" ? (
            <ul className="ws-menu-list">
              {list.map((item, i) => (
                <li key={i}>
                  <div className="ws-menu-row">
                    <h3>{item.name}</h3>
                    <span className="ws-leader" aria-hidden="true" />
                    {item.price ? <strong className="ws-price">{item.price}</strong> : null}
                  </div>
                  {item.description ? <p>{item.description}</p> : null}
                </li>
              ))}
            </ul>
          ) : (
            <div className="ws-grid">
              {list.map((item, i) => (
                <article className={look.services === "tiles" ? "ws-tile" : "ws-card"} key={i}>
                  {look.services === "numbered" ? <span className="ws-num">{i + 1}</span> : null}
                  <h3>{item.name}</h3>
                  {item.description ? <p>{item.description}</p> : null}
                  {item.price ? <strong className="ws-price">{item.price}</strong> : null}
                </article>
              ))}
            </div>
          )}
        </section>
      );
    }
    case "GALLERY": {
      const pics = ids(c).map((id) => ({ id, url: imageUrl(id) })).filter((p) => p.url);
      return (
        <section className="ws-section ws-gallery-section" id="gallery">
          <Head eyebrow="Gallery" title={title} />
          {pics.length === 0 ? (
            <div className="ws-gallery" aria-label="Your pictures will show here">
              {[0, 1, 2, 3, 4, 5].map((n) => <div className="ws-ph" key={n} />)}
            </div>
          ) : (
            <div className="ws-gallery" data-many={pics.length >= 5}>
              {pics.map((p) => <Pic key={p.id} src={p.url as string} />)}
            </div>
          )}
        </section>
      );
    }
    case "STATS": {
      const list = stats(c, mode === "live");
      return (
        <section className="ws-stats" id="stats" aria-label={title || "In numbers"}>
          <dl className="ws-stats-grid">
            {list.map((s, i) => (
              <div className="ws-stat" key={i}>
                <dt>{s.label}</dt>
                <dd>{s.value}</dd>
              </div>
            ))}
          </dl>
        </section>
      );
    }
    case "PROCESS": {
      const list = titled(c, mode === "live");
      return (
        <section className="ws-section ws-process" id="process">
          <Head eyebrow="How we work" title={title} intro={str(c, "intro")} />
          <ol className="ws-steps">
            {list.map((s, i) => (
              <li className="ws-step" key={i}>
                <span className="ws-step-num" aria-hidden="true">{String(i + 1).padStart(2, "0")}</span>
                <h3>{s.title}</h3>
                {s.description ? <p>{s.description}</p> : null}
              </li>
            ))}
          </ol>
        </section>
      );
    }
    case "WHY_US": {
      const list = titled(c, mode === "live");
      return (
        <section className="ws-section ws-why" id="why">
          <Head eyebrow="Why us" title={title} intro={str(c, "intro")} />
          <div className="ws-grid ws-why-grid">
            {list.map((s, i) => (
              <article className="ws-why-card" key={i}>
                <span className="ws-tick" aria-hidden="true">✓</span>
                <h3>{s.title}</h3>
                {s.description ? <p>{s.description}</p> : null}
              </article>
            ))}
          </div>
        </section>
      );
    }
    case "WHATSAPP_CTA":
      return (
        <section className="ws-cta" id="book">
          <div className="ws-cta-inner">
            {title ? <h2>{title}</h2> : null}
            {str(c, "note") ? <p>{str(c, "note")}</p> : null}
            {wa ? (
              <a className="ws-btn" href={`https://wa.me/${wa}`}>Open WhatsApp</a>
            ) : (
              <p className="ws-muted">Add your WhatsApp number under “My details”.</p>
            )}
          </div>
        </section>
      );
    case "TESTIMONIALS":
      return (
        <section className="ws-section" id="reviews">
          <Head eyebrow="Reviews" title={title} />
          <div className="ws-grid ws-quotes">
            {reviews(c, mode === "live").map((r, i) => (
              <figure className="ws-quote" key={i}>
                <blockquote>{r.quote}</blockquote>
                {r.name ? <figcaption>{r.name}</figcaption> : null}
              </figure>
            ))}
          </div>
        </section>
      );
    case "FAQ":
      return (
        <section className="ws-section ws-faq-section" id="faq">
          <Head eyebrow="FAQ" title={title} />
          <div className="ws-faq">
            {questions(c, mode === "live").map((q, i) => (
              <details key={i} className="ws-faq-item">
                <summary>{q.question}</summary>
                <p>{q.answer}</p>
              </details>
            ))}
          </div>
        </section>
      );
    default:
      return null;
  }
}

/** Opening hours, location or contact details, shown side by side in one "Get in touch" band. */
function InfoCard({ section, site, wa, mode }: {
  section: SectionView;
  site: SiteView;
  wa: string | null;
  mode: Props["mode"];
}) {
  const b = site.business;
  const title = str(section.content, "title");
  switch (section.type) {
    case "HOURS": {
      const rows = sortHours(b.openingHours);
      return (
        <div className="ws-info-card">
          {title ? <h3>{title}</h3> : null}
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
        </div>
      );
    }
    case "LOCATION":
      return (
        <div className="ws-info-card">
          {title ? <h3>{title}</h3> : null}
          <p className="ws-prose">{b.areaServed || "Add where you work under “My details”."}</p>
        </div>
      );
    default: {
      const nothing = mode === "edit" && !b.phone && !b.email && !wa;
      return (
        <div className="ws-info-card">
          {title ? <h3>{title}</h3> : null}
          {nothing ? <p className="ws-muted">Add your contact details under “My details”.</p> : null}
          <ul className="ws-contact">
            {b.phone ? <li>Call: <a href={`tel:${b.phone.replace(/[^\d+]/g, "")}`}>{b.phone}</a></li> : null}
            {wa ? <li>WhatsApp: <a href={`https://wa.me/${wa}`}>{b.whatsapp}</a></li> : null}
            {b.email ? <li>Email: <a href={`mailto:${b.email}`}>{b.email}</a></li> : null}
          </ul>
          {section.type === "CONTACT" ? (
            mode === "live" ? (
              <ContactForm subdomain={site.subdomain} />
            ) : (
              <p className="ws-muted">Visitors will also see a “Send us a message” form here once you publish.</p>
            )
          ) : null}
        </div>
      );
    }
  }
}
