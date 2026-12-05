"use client";

import { Suspense, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import {
  ApiError,
  getMe,
  getShop,
  listProducts,
  saveShopSettings,
  type Product,
  type ShopOverview,
} from "@/lib/api";
import { pickBusiness } from "@/lib/active-business";
import { Alert, Button, Loading, PageHeader, StatusBadge } from "@/components/ui";
import OrdersPanel from "@/components/shop/OrdersPanel";
import ProductsPanel from "@/components/shop/ProductsPanel";
import SettingsPanel from "@/components/shop/SettingsPanel";

type Tab = "orders" | "products" | "settings";

function ShopInner() {
  const router = useRouter();
  const params = useSearchParams();
  const highlight = params.get("order");
  const [businessId, setBusinessId] = useState<string | null>(null);
  const [shop, setShop] = useState<ShopOverview | null>(null);
  const [products, setProducts] = useState<Product[]>([]);
  const [tab, setTab] = useState<Tab>("orders");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    (async () => {
      const me = await getMe();
      const biz = pickBusiness(me.businesses);
      if (!biz) {
        router.push("/dashboard");
        return;
      }
      setBusinessId(biz.id);
      const [overview, items] = await Promise.all([getShop(biz.id), listProducts(biz.id)]);
      setShop(overview);
      setProducts(items);
      if (!highlight && items.length === 0) setTab("products");
    })().catch((e) => {
      if (e instanceof ApiError && e.status === 401) router.push("/login");
      else setError(e instanceof Error ? e.message : "We couldn't load your shop.");
    });
  }, [router, highlight]);

  const refresh = useCallback(() => {
    if (businessId) getShop(businessId).then(setShop).catch(() => {});
  }, [businessId]);

  async function setOpen(enabled: boolean) {
    if (!businessId || !shop) return;
    setBusy(true);
    setError(null);
    try {
      setShop(await saveShopSettings(businessId, {
        enabled,
        collectionEnabled: shop.fulfilment.collection,
        collectionNote: shop.fulfilment.collectionNote ?? "",
        deliveryEnabled: shop.fulfilment.delivery,
        deliveryFeeCents: shop.fulfilment.deliveryFeeCents,
        deliveryNote: shop.fulfilment.deliveryNote ?? "",
        minOrderCents: shop.fulfilment.minOrderCents,
        eftEnabled: shop.payment.eft,
        cashEnabled: shop.payment.cash,
      }));
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't change that.");
    } finally {
      setBusy(false);
    }
  }

  if (error && !shop) {
    return (
      <div className="app-page">
        <Alert kind="error">{error}</Alert>
      </div>
    );
  }
  if (!shop || !businessId) return <Loading label="Loading your shop…" />;

  if (!shop.available) {
    return (
      <div className="app-page app-page-narrow">
        <PageHeader eyebrow="Shop" title="Sell online" subtitle="Take orders on your website and get paid straight into your bank account." />
        <div className="panel panel-highlight">
          <div>
            <span className="panel-label">E-commerce plan</span>
            <h2 className="panel-title">Open your own online shop</h2>
            <p className="panel-text">{shop.upgradeMessage}</p>
          </div>
          <Link href="/billing" className="btn btn-primary btn-lg">See plans</Link>
        </div>
      </div>
    );
  }

  const shopUrl = shop.site ? `/site/${shop.site.subdomain}/shop` : null;
  const canOpen = products.length > 0 && (shop.payment.eft || shop.payment.cash);
  const checklist = [
    { done: products.length > 0, label: "Add at least one product", tab: "products" as Tab },
    { done: shop.bank.configured || shop.payment.cash, label: "Add your bank account (or allow cash)", tab: "settings" as Tab },
    { done: !!shop.site?.published, label: "Publish your website", href: "/website" },
  ];

  return (
    <div className="app-page">
      <PageHeader
        eyebrow="Shop"
        title="My online shop"
        subtitle={
          <>
            <StatusBadge tone={shop.enabled ? "ok" : "neutral"}>{shop.enabled ? "Open for orders" : "Closed"}</StatusBadge>{" "}
            {shop.counts.newOrders > 0 ? (
              <span className="muted-inline">{shop.counts.newOrders} new {shop.counts.newOrders === 1 ? "order" : "orders"}</span>
            ) : null}
          </>
        }
        actions={
          <>
            {shop.enabled && shopUrl && shop.site?.published ? (
              <a href={shopUrl} target="_blank" rel="noreferrer" className="btn btn-secondary">View my shop ↗</a>
            ) : null}
            {shop.enabled ? (
              <Button variant="ghost" disabled={busy} onClick={() => setOpen(false)}>Close shop</Button>
            ) : (
              <Button disabled={busy || !canOpen} onClick={() => setOpen(true)}>Open my shop</Button>
            )}
          </>
        }
      />
      {error ? <Alert kind="error">{error}</Alert> : null}

      {!shop.enabled ? (
        <div className="panel shop-checklist">
          <h2 className="panel-title">Get your shop ready</h2>
          <ul>
            {checklist.map((c) => (
              <li key={c.label} className={c.done ? "done" : ""}>
                <span className="check-dot" aria-hidden="true">{c.done ? "✓" : ""}</span>
                {c.done ? (
                  c.label
                ) : c.href ? (
                  <Link href={c.href}>{c.label}</Link>
                ) : (
                  <button type="button" className="link-button" onClick={() => setTab(c.tab!)}>{c.label}</button>
                )}
              </li>
            ))}
          </ul>
        </div>
      ) : null}

      <div className="tabs" role="tablist" aria-label="Shop">
        {([["orders", `Orders${shop.counts.newOrders ? ` (${shop.counts.newOrders})` : ""}`], ["products", `Products (${products.length})`],
          ["settings", "Payment and delivery"]] as [Tab, string][]).map(([key, label]) => (
          <button key={key} role="tab" aria-selected={tab === key} className={`tab ${tab === key ? "active" : ""}`}
            onClick={() => setTab(key)}>
            {label}
          </button>
        ))}
      </div>

      {tab === "orders" ? <OrdersPanel businessId={businessId} highlight={highlight} onCountsChange={refresh} /> : null}
      {tab === "products" ? (
        <ProductsPanel businessId={businessId} products={products} onChange={(p) => { setProducts(p); refresh(); }} />
      ) : null}
      {tab === "settings" ? <SettingsPanel businessId={businessId} shop={shop} onChange={setShop} /> : null}
    </div>
  );
}

export default function ShopPage() {
  return (
    <Suspense fallback={<Loading label="Loading your shop…" />}>
      <ShopInner />
    </Suspense>
  );
}
