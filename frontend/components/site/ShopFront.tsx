"use client";

import { FormEvent, useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { API, productImageUrl, rands, type Catalogue, type PublicProduct } from "@/lib/shop-types";

type Cart = Record<string, number>;
type Step = "browse" | "checkout";

const MAX_QTY = 99;

function loadCart(subdomain: string, products: PublicProduct[]): Cart {
  try {
    const raw = JSON.parse(localStorage.getItem(`bw-cart:${subdomain}`) || "{}") as Cart;
    const valid: Cart = {};
    for (const p of products) {
      const q = Number(raw[p.id]);
      if (p.inStock && Number.isInteger(q) && q > 0) valid[p.id] = Math.min(q, MAX_QTY);
    }
    return valid;
  } catch {
    return {};
  }
}

function newKey() {
  return typeof crypto !== "undefined" && "randomUUID" in crypto
    ? crypto.randomUUID()
    : `k-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

export default function ShopFront({ subdomain, catalogue, base }: { subdomain: string; catalogue: Catalogue; base: string }) {
  const router = useRouter();
  const { products, fulfilment, payment } = catalogue;
  const [cart, setCart] = useState<Cart>({});
  const [loaded, setLoaded] = useState(false);
  const [category, setCategory] = useState<string | null>(null);
  const [step, setStep] = useState<Step>("browse");
  const [method, setMethod] = useState<"COLLECTION" | "DELIVERY">(fulfilment.collection ? "COLLECTION" : "DELIVERY");
  const [pay, setPay] = useState<"EFT" | "CASH">(payment.eft ? "EFT" : "CASH");
  const [key, setKey] = useState(newKey);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setCart(loadCart(subdomain, products));
    setLoaded(true);
  }, [subdomain, products]);

  useEffect(() => {
    if (loaded) localStorage.setItem(`bw-cart:${subdomain}`, JSON.stringify(cart));
  }, [cart, loaded, subdomain]);

  const categories = useMemo(
    () => Array.from(new Set(products.map((p) => p.category).filter((c): c is string => !!c))),
    [products],
  );
  const shown = category ? products.filter((p) => p.category === category) : products;
  const lines = products.filter((p) => cart[p.id]).map((p) => ({ product: p, qty: cart[p.id] }));
  const count = lines.reduce((n, l) => n + l.qty, 0);
  const subtotal = lines.reduce((s, l) => s + l.product.priceCents * l.qty, 0);
  const delivery = method === "DELIVERY" ? fulfilment.deliveryFeeCents : 0;
  const belowMinimum = subtotal < fulfilment.minOrderCents;

  function setQty(id: string, qty: number) {
    setCart((c) => {
      const next = { ...c };
      if (qty <= 0) delete next[id];
      else next[id] = Math.min(qty, MAX_QTY);
      return next;
    });
    setKey(newKey()); // the cart changed, so a retry is a new order
  }

  async function placeOrder(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    setBusy(true);
    setError(null);
    try {
      const res = await fetch(`${API}/api/v1/public/shops/${encodeURIComponent(subdomain)}/orders`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          items: lines.map((l) => ({ productId: l.product.id, quantity: l.qty })),
          customerName: f.get("name"),
          customerPhone: f.get("phone"),
          customerEmail: f.get("email") || null,
          fulfilment: method,
          deliveryAddress: method === "DELIVERY" ? f.get("address") : null,
          note: f.get("note") || null,
          paymentMethod: pay,
          idempotencyKey: key,
          website: f.get("website"),
        }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body.message || "We couldn't place your order. Please try again.");
        return;
      }
      localStorage.removeItem(`bw-cart:${subdomain}`);
      router.push(`${base}/shop/order/${body.token}`);
    } catch {
      setError("We couldn't reach the shop. Check your connection and try again.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="shopfront">
      <div className="shopfront-head">
        <h1>Shop</h1>
        <p>
          {fulfilment.collection && fulfilment.delivery
            ? "Collect or get it delivered."
            : fulfilment.delivery
              ? "We deliver to you."
              : "Order online and collect."}{" "}
          {payment.eft ? "Pay by EFT" : ""}
          {payment.eft && payment.cash ? " or " : ""}
          {payment.cash ? (payment.eft ? "cash" : "Pay cash") : ""}.
        </p>
      </div>

      <div className="shopfront-layout">
        <div>
          {step === "browse" ? (
            <>
              {categories.length > 1 ? (
                <div className="shop-chips" role="tablist" aria-label="Categories">
                  <button role="tab" aria-selected={category === null} className={category === null ? "on" : ""}
                    onClick={() => setCategory(null)}>All</button>
                  {categories.map((c) => (
                    <button key={c} role="tab" aria-selected={category === c} className={category === c ? "on" : ""}
                      onClick={() => setCategory(c)}>{c}</button>
                  ))}
                </div>
              ) : null}
              {products.length === 0 ? <p className="ws-muted">New products are coming soon.</p> : null}
              <div className="shop-grid">
                {shown.map((p) => (
                  <article key={p.id} className={`shop-card ${p.inStock ? "" : "sold-out"}`}>
                    <div className="shop-card-img">
                      {p.imageAssetIds[0] ? (
                        // eslint-disable-next-line @next/next/no-img-element
                        <img src={productImageUrl(subdomain, p.imageAssetIds[0])} alt={p.name} loading="lazy" />
                      ) : (
                        <span aria-hidden="true">{p.name.slice(0, 1)}</span>
                      )}
                      {!p.inStock ? <span className="shop-badge">Sold out</span> : null}
                    </div>
                    <div className="shop-card-body">
                      <h2>{p.name}</h2>
                      {p.description ? <p>{p.description}</p> : null}
                      <div className="shop-card-foot">
                        <strong>{rands(p.priceCents)}</strong>
                        {p.inStock ? (
                          cart[p.id] ? (
                            <Stepper qty={cart[p.id]} onChange={(q) => setQty(p.id, q)} label={p.name} />
                          ) : (
                            <button className="ws-btn ws-btn-small" onClick={() => setQty(p.id, 1)}>Add</button>
                          )
                        ) : null}
                      </div>
                    </div>
                  </article>
                ))}
              </div>
            </>
          ) : (
            <form className="checkout" onSubmit={placeOrder}>
              <button type="button" className="link-back" onClick={() => setStep("browse")}>← Back to the shop</button>
              <h2>Your details</h2>
              {error ? <p className="checkout-error" role="alert">{error}</p> : null}
              <label>
                <span>Your name</span>
                <input name="name" required maxLength={120} autoComplete="name" />
              </label>
              <label>
                <span>Cellphone number</span>
                <input name="phone" type="tel" required autoComplete="tel" placeholder="072 123 4567" />
              </label>
              <label>
                <span>Email (optional, for your receipt)</span>
                <input name="email" type="email" autoComplete="email" />
              </label>
              {/* Honeypot: hidden from people, filled in by bots. */}
              <label className="hp" aria-hidden="true">
                <span>Website</span>
                <input name="website" tabIndex={-1} autoComplete="off" />
              </label>

              {fulfilment.collection && fulfilment.delivery ? (
                <fieldset>
                  <legend>Collection or delivery</legend>
                  <Choice name="fulfilment" checked={method === "COLLECTION"} onChange={() => setMethod("COLLECTION")}
                    title="I'll collect" note={fulfilment.collectionNote} />
                  <Choice name="fulfilment" checked={method === "DELIVERY"} onChange={() => setMethod("DELIVERY")}
                    title={`Deliver to me${fulfilment.deliveryFeeCents ? ` (${rands(fulfilment.deliveryFeeCents)})` : ""}`}
                    note={fulfilment.deliveryNote} />
                </fieldset>
              ) : (
                <p className="checkout-note">
                  {method === "DELIVERY"
                    ? `Delivery${fulfilment.deliveryFeeCents ? ` costs ${rands(fulfilment.deliveryFeeCents)}` : " is free"}. ${fulfilment.deliveryNote ?? ""}`
                    : `Collection. ${fulfilment.collectionNote ?? ""}`}
                </p>
              )}
              {method === "DELIVERY" ? (
                <label>
                  <span>Delivery address</span>
                  <textarea name="address" required maxLength={500} autoComplete="street-address" rows={3} />
                </label>
              ) : null}

              {payment.eft && payment.cash ? (
                <fieldset>
                  <legend>How you&apos;ll pay</legend>
                  <Choice name="payment" checked={pay === "EFT"} onChange={() => setPay("EFT")} title="EFT"
                    note="We'll show you the bank details after you order." />
                  <Choice name="payment" checked={pay === "CASH"} onChange={() => setPay("CASH")}
                    title={`Cash on ${method === "DELIVERY" ? "delivery" : "collection"}`} />
                </fieldset>
              ) : (
                <p className="checkout-note">
                  {pay === "EFT"
                    ? "You'll pay by EFT. We'll show you the bank details after you order."
                    : `You'll pay cash on ${method === "DELIVERY" ? "delivery" : "collection"}.`}
                </p>
              )}
              <label>
                <span>Note for the business (optional)</span>
                <textarea name="note" maxLength={500} rows={2} />
              </label>
              <button type="submit" className="ws-btn checkout-submit" disabled={busy || lines.length === 0 || belowMinimum}>
                {busy ? "Placing your order…" : `Place order · ${rands(subtotal + delivery)}`}
              </button>
            </form>
          )}
        </div>

        <aside className="cart" aria-label="Your cart">
          <h2>Your cart {count ? <span className="cart-count">{count}</span> : null}</h2>
          {lines.length === 0 ? (
            <p className="ws-muted">Your cart is empty.</p>
          ) : (
            <>
              <ul className="cart-lines">
                {lines.map((l) => (
                  <li key={l.product.id}>
                    <span className="cart-name">{l.product.name}</span>
                    <Stepper qty={l.qty} onChange={(q) => setQty(l.product.id, q)} label={l.product.name} />
                    <span className="cart-price">{rands(l.product.priceCents * l.qty)}</span>
                  </li>
                ))}
              </ul>
              <dl className="cart-totals">
                <dt>Subtotal</dt>
                <dd>{rands(subtotal)}</dd>
                {step === "checkout" && delivery > 0 ? (
                  <>
                    <dt>Delivery</dt>
                    <dd>{rands(delivery)}</dd>
                  </>
                ) : null}
                <dt className="total">Total</dt>
                <dd className="total">{rands(subtotal + (step === "checkout" ? delivery : 0))}</dd>
              </dl>
              {belowMinimum ? (
                <p className="cart-min">The minimum order is {rands(fulfilment.minOrderCents)}.</p>
              ) : null}
              {step === "browse" ? (
                <button className="ws-btn cart-checkout" disabled={belowMinimum} onClick={() => setStep("checkout")}>
                  Checkout
                </button>
              ) : null}
            </>
          )}
        </aside>
      </div>

      {step === "browse" && count > 0 ? (
        <button className="cart-bar" onClick={() => setStep("checkout")} disabled={belowMinimum}>
          <span>{count} {count === 1 ? "item" : "items"} · {rands(subtotal)}</span>
          <strong>{belowMinimum ? `Minimum ${rands(fulfilment.minOrderCents)}` : "Checkout →"}</strong>
        </button>
      ) : null}
    </div>
  );
}

function Stepper({ qty, onChange, label }: { qty: number; onChange: (q: number) => void; label: string }) {
  return (
    <span className="qty">
      <button type="button" aria-label={`One less ${label}`} onClick={() => onChange(qty - 1)}>−</button>
      <span aria-live="polite">{qty}</span>
      <button type="button" aria-label={`One more ${label}`} disabled={qty >= MAX_QTY} onClick={() => onChange(qty + 1)}>+</button>
    </span>
  );
}

function Choice({ name, checked, onChange, title, note }: {
  name: string;
  checked: boolean;
  onChange: () => void;
  title: string;
  note?: string | null;
}) {
  return (
    <label className={`choice ${checked ? "on" : ""}`}>
      <input type="radio" name={name} checked={checked} onChange={onChange} />
      <span>
        <strong>{title}</strong>
        {note ? <small>{note}</small> : null}
      </span>
    </label>
  );
}
