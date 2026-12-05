"use client";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { usePathname } from "next/navigation";
import { getMe, getNotifications, logout, type Notifications } from "@/lib/api";
import { pickBusiness, setActiveBusiness } from "@/lib/active-business";
import { supportWhatsappUrl } from "@/lib/contact";
import { NOTIFICATIONS_EVENT } from "@/lib/notifications";
import LiveChat from "@/components/LiveChat";
import { ThemeToggle } from "@/components/ThemeProvider";
import { Icon, type IconName } from "@/components/icons";

type NavLink = { href: string; label: string; icon: IconName; badge?: keyof Notifications };
type NavGroup = { title: string; links: NavLink[] };

const APP_GROUPS: NavGroup[] = [
  {
    title: "Overview",
    links: [{ href: "/dashboard", label: "Dashboard", icon: "home" }],
  },
  {
    title: "Your website",
    links: [
      { href: "/website", label: "My website", icon: "website" },
      { href: "/brand", label: "Logo and colours", icon: "palette" },
      { href: "/domain", label: "Domain", icon: "globe" },
    ],
  },
  {
    title: "Customers",
    links: [
      { href: "/enquiries", label: "Messages", icon: "message", badge: "newEnquiries" },
      { href: "/shop", label: "Shop", icon: "shop" },
      { href: "/email", label: "Email", icon: "mail" },
    ],
  },
  {
    title: "Account",
    links: [
      { href: "/billing", label: "My plan", icon: "card" },
      { href: "/support", label: "Support", icon: "help", badge: "supportUnread" },
      { href: "/account", label: "My account", icon: "user" },
    ],
  },
];
/** Shown to Brightway team members on customer pages, so they can always get back to the admin area. */
const TEAM_GROUP: NavGroup = { title: "Brightway team", links: [{ href: "/admin", label: "Admin", icon: "shield" }] };
/** What the Brightway team sees on /admin. The admin page has its own tabs. */
const STAFF_GROUPS: NavGroup[] = [
  { title: "Brightway team", links: [{ href: "/admin", label: "Admin overview", icon: "shield" }] },
  { title: "Account", links: [{ href: "/account", label: "My account", icon: "user" }] },
];
const AUTH_PATHS = ["/login", "/register", "/verify-email", "/forgot-password", "/reset-password", "/account/confirm-email"];
const MARKETING_PATHS = ["/terms", "/privacy"];
type Area = "marketing" | "auth" | "app";
function areaFor(path: string): Area {
  if (path === "/" || MARKETING_PATHS.includes(path)) return "marketing";
  if (AUTH_PATHS.some((p) => path.startsWith(p))) return "auth";
  return "app";
}
/** True on the page itself and its sub-pages, but not on a sibling like /websites/new for /website. */
function isActive(path: string, href: string) {
  return path === href || path.startsWith(`${href}/`);
}
function Logo() {
  return (
    <Link href="/" className="logo" aria-label="Brightway Digital home">
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src="/brightway-logo-trim.png" alt="Brightway Digital" />
    </Link>
  );
}
function initials(name: string) {
  const words = name.replace(/[^A-Za-z0-9\u00C0-\u024F ]/g, " ").trim().split(/\s+/).filter(Boolean);
  const letters = words.length > 1 ? words[0][0] + words[1][0] : (words[0] ?? "?").slice(0, 2);
  return letters.toUpperCase();
}

type Me = Awaited<ReturnType<typeof getMe>>;

/** The signed-in person, loaded once per page load. */
function useMe(enabled: boolean) {
  const [me, setMe] = useState<Me | null>(null);
  useEffect(() => {
    if (!enabled) return;
    getMe().then(setMe).catch(() => setMe(null));
  }, [enabled]);
  return me;
}

/** Badge counts. Refreshed on navigation, when the tab gets focus, when a page asks, and every minute. */
function useNotifications(me: Me | null, path: string) {
  const [counts, setCounts] = useState<Notifications>({ supportUnread: 0, newEnquiries: 0 });
  const businessId = me && me.role === "CUSTOMER" ? pickBusiness(me.businesses)?.id ?? null : null;
  const customer = me?.role === "CUSTOMER";
  const load = useCallback(() => {
    if (!customer) return;
    getNotifications(businessId).then(setCounts).catch(() => undefined);
  }, [customer, businessId]);
  useEffect(() => {
    load();
  }, [load, path]);
  useEffect(() => {
    if (!customer) return;
    const timer = window.setInterval(load, 60_000);
    const onFocus = () => load();
    window.addEventListener("focus", onFocus);
    window.addEventListener(NOTIFICATIONS_EVENT, onFocus);
    return () => {
      window.clearInterval(timer);
      window.removeEventListener("focus", onFocus);
      window.removeEventListener(NOTIFICATIONS_EVENT, onFocus);
    };
  }, [customer, load]);
  return counts;
}

/** Which website the pages are about. A plain card when there is nothing to switch to. */
function BusinessSwitcher({ me, path }: { me: Me; path: string }) {
  const current = pickBusiness(me.businesses);
  if (!current && !me.addWebsite.allowed) return null;
  const canSwitch = me.businesses.length > 1 || me.addWebsite.allowed;
  const name = current?.name ?? "Add a website";
  return (
    <div className="side-biz">
      <span className="side-label">Website</span>
      {canSwitch ? (
        <label className="biz-switch biz-card">
          <span className="biz-avatar" aria-hidden="true">{initials(name)}</span>
          <span className="visually-hidden">Website you are working on</span>
          <select
            value={current?.id ?? ""}
            onChange={(e) => {
              if (e.target.value === "__add") {
                window.location.href = "/websites/new";
                return;
              }
              setActiveBusiness(e.target.value);
              if (path.startsWith("/websites/new")) window.location.href = "/dashboard";
              else window.location.reload();
            }}
          >
            {me.businesses.map((b) => (
              <option key={b.id} value={b.id}>{b.name}</option>
            ))}
            <option value="__add">+ Add another website</option>
          </select>
          <Icon name="down" size={16} />
        </label>
      ) : (
        <div className="biz-card">
          <span className="biz-avatar" aria-hidden="true">{initials(name)}</span>
          <strong className="truncate">{name}</strong>
        </div>
      )}
    </div>
  );
}

/** The person signed in, with a link to their account, the theme switch and log out. */
function UserCard({ me, path }: { me: Me | null; path: string }) {
  const name = me?.fullName ?? "";
  return (
    <div className="side-user">
      <Link
        href="/account"
        className={isActive(path, "/account") ? "side-user-link active" : "side-user-link"}
        aria-label="My account"
      >
        <span className="side-user-avatar" aria-hidden="true">{me ? initials(name) : ""}</span>
        <span className="side-user-text">
          <strong className="truncate">{name || "My account"}</strong>
          <small className="truncate">{me?.email ?? ""}</small>
        </span>
      </Link>
      <div className="side-user-actions">
        <ThemeToggle />
        <button type="button" className="theme-toggle" onClick={() => logout()} aria-label="Log out" title="Log out">
          <Icon name="logout" size={18} />
        </button>
      </div>
    </div>
  );
}

function badgeText(n: number) {
  return n > 99 ? "99+" : String(n);
}

export function SiteHeader() {
  const path = usePathname() || "/";
  const area = areaFor(path);
  // The Brightway team gets its own menu on /admin, without the customer chat widget.
  const staffArea = path === "/admin" || path.startsWith("/admin/");
  const me = useMe(area === "app");
  const counts = useNotifications(area === "app" && !staffArea ? me : null, path);
  const isTeam = !!me && me.role !== "CUSTOMER";
  // Business email is on hold until the team switches it on (Admin > Settings > business_email).
  const emailOn = !!me?.features?.businessEmail;
  const customerGroups = APP_GROUPS.map((g) => ({
    ...g,
    links: g.links.filter((l) => l.href !== "/email" || emailOn),
  }));
  const groups = staffArea ? STAFF_GROUPS : isTeam ? [...customerGroups, TEAM_GROUP] : customerGroups;
  // Phones and tablets: the menu is hidden behind a button instead of a sideways-scrolling strip.
  const [menuOpen, setMenuOpen] = useState(false);
  useEffect(() => setMenuOpen(false), [path]);
  useEffect(() => {
    if (!menuOpen) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMenuOpen(false);
    };
    document.addEventListener("keydown", onKey);
    document.body.classList.add("menu-open");
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.classList.remove("menu-open");
    };
  }, [menuOpen]);
  const headerClass = area === "app" ? `site-header site-header-app${menuOpen ? " menu-is-open" : ""}` : "site-header";
  return (
    <header className={headerClass}>
      <Logo />
      {area === "marketing" && (
        <nav className="site-nav" aria-label="Main">
          <Link href="/#how" className="site-nav-extra">How it works</Link>
          <Link href="/#pricing" className="site-nav-extra">Pricing</Link>
          <Link href="/#faq" className="site-nav-extra">Questions</Link>
          <Link href="/login">Log in</Link>
          <Link href="/register" className="btn btn-primary">Start my website</Link>
          <ThemeToggle />
        </nav>
      )}
      {area === "auth" && (
        <nav className="site-nav" aria-label="Account">
          {path.startsWith("/login") ? (
            <>
              <span className="site-nav-extra site-nav-muted">New to Brightway?</span>
              <Link href="/register" className="btn btn-secondary">Create an account</Link>
            </>
          ) : (
            <>
              <span className="site-nav-extra site-nav-muted">Already have an account?</span>
              <Link href="/login" className="btn btn-secondary">Log in</Link>
            </>
          )}
          <ThemeToggle />
        </nav>
      )}
      {area === "app" && (
        <>
          {!staffArea && me && me.role === "CUSTOMER" ? <LiveChat name={me.fullName} email={me.email} /> : null}
          {!staffArea && me ? <BusinessSwitcher me={me} path={path} /> : null}
          <button
            type="button"
            className="menu-toggle"
            aria-expanded={menuOpen}
            aria-controls="app-menu"
            onClick={() => setMenuOpen((o) => !o)}
          >
            <Icon name={menuOpen ? "close" : "menu"} size={22} />
            <span>{menuOpen ? "Close" : "Menu"}</span>
          </button>
          <nav className="app-nav" id="app-menu" aria-label="Account">
            {groups.map((g) => (
              <div key={g.title} className="app-nav-group">
                <span className="app-nav-title">{g.title}</span>
                {g.links.map((l) => {
                  const active = isActive(path, l.href);
                  const count = l.badge ? counts[l.badge] : 0;
                  return (
                    <Link
                      key={l.href}
                      href={l.href}
                      className={active ? "app-nav-link active" : "app-nav-link"}
                      aria-current={active ? "page" : undefined}
                    >
                      <Icon name={l.icon} size={18} />
                      <span>{l.label}</span>
                      {count > 0 ? (
                        <span className="nav-badge" aria-label={`${count} new`}>{badgeText(count)}</span>
                      ) : null}
                    </Link>
                  );
                })}
              </div>
            ))}
          </nav>
          <div className="app-side-foot">
            <UserCard me={me} path={path} />
          </div>
        </>
      )}
    </header>
  );
}
export function SiteFooter() {
  const path = usePathname() || "/";
  const area = areaFor(path);
  const year = new Date().getFullYear();
  const whatsapp = supportWhatsappUrl();

  if (area !== "marketing") {
    return (
      <footer className="app-footer">
        <span>© {year} Brightway Digital</span>
        <span>
          <Link href="/terms">Terms</Link> · <Link href="/privacy">Privacy</Link>
          {whatsapp ? <> · <a href={whatsapp}>Help on WhatsApp</a></> : null}
        </span>
      </footer>
    );
  }

  return (
    <footer className="site-footer">
      <div className="site-footer-inner">
        <div className="site-footer-brand">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/brightway-logo-trim.png" alt="Brightway Digital" />
          <p>A professional website for every South African business.</p>
        </div>
        <div className="site-footer-links">
          <h4>Product</h4>
          <Link href="/#how">How it works</Link>
          <Link href="/#pricing">Pricing</Link>
          <Link href="/#faq">Questions</Link>
        </div>
        <div className="site-footer-links">
          <h4>Account</h4>
          <Link href="/register">Start my website</Link>
          <Link href="/login">Log in</Link>
        </div>
        <div className="site-footer-links">
          <h4>Legal</h4>
          <Link href="/terms">Terms of service</Link>
          <Link href="/privacy">Privacy policy</Link>
        </div>
      </div>
      <p className="site-footer-copy">© {year} Brightway Digital</p>
    </footer>
  );
}
