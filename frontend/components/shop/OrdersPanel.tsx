"use client";

import { useCallback, useEffect, useState } from "react";
import { changeOrderStatus, formatRands, listOrders, type OrderStatus, type OwnerOrder } from "@/lib/api";
import { whatsappDigits } from "@/components/site/SiteRenderer";
import { Alert, Button, StatusBadge } from "@/components/ui";

const FILTERS: { value: OrderStatus | "ALL"; label: string }[] = [
  { value: "ALL", label: "All" },
  { value: "NEW", label: "New" },
  { value: "PAID", label: "Paid" },
  { value: "READY", label: "Ready" },
  { value: "COMPLETED", label: "Completed" },
  { value: "CANCELLED", label: "Cancelled" },
];

const ACTION_LABEL: Record<OrderStatus, string> = {
  NEW: "Mark as new",
  PAID: "Mark as paid",
  READY: "Ready for collection or delivery",
  COMPLETED: "Mark as completed",
  CANCELLED: "Cancel order",
};

function tone(status: OrderStatus): "ok" | "neutral" | "warn" | "error" {
  if (status === "NEW") return "warn";
  if (status === "CANCELLED") return "error";
  if (status === "COMPLETED") return "neutral";
  return "ok";
}

export default function OrdersPanel({ businessId, highlight, onCountsChange }: {
  businessId: string;
  highlight?: string | null;
  onCountsChange?: () => void;
}) {
  const [filter, setFilter] = useState<OrderStatus | "ALL">("ALL");
  const [orders, setOrders] = useState<OwnerOrder[] | null>(null);
  const [open, setOpen] = useState<string | null>(highlight ?? null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);

  const load = useCallback(() => {
    setError(null);
    listOrders(businessId, filter === "ALL" ? undefined : filter)
      .then(setOrders)
      .catch((e) => setError(e instanceof Error ? e.message : "We couldn't load your orders."));
  }, [businessId, filter]);

  useEffect(load, [load]);

  async function move(order: OwnerOrder, status: OrderStatus) {
    if (status === "CANCELLED" && !window.confirm(`Cancel order ${order.orderNumber}?`)) return;
    setBusy(order.id);
    setError(null);
    try {
      const updated = await changeOrderStatus(businessId, order.id, status);
      setOrders((list) => (list ?? []).map((o) => (o.id === updated.id ? updated : o)));
      onCountsChange?.();
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't update that order.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <section className="panel">
      <div className="panel-head">
        <h2 className="panel-title">Orders</h2>
        <Button variant="ghost" onClick={load}>Refresh</Button>
      </div>
      <div className="tabs" role="tablist" aria-label="Filter orders">
        {FILTERS.map((f) => (
          <button key={f.value} role="tab" aria-selected={filter === f.value}
            className={`tab ${filter === f.value ? "active" : ""}`} onClick={() => setFilter(f.value)}>
            {f.label}
          </button>
        ))}
      </div>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {orders === null && !error ? (
        <div className="loading" role="status">
          <span className="spinner" aria-hidden="true" />
          Loading orders…
        </div>
      ) : null}
      {orders && orders.length === 0 ? (
        <div className="empty">
          <p>{filter === "ALL" ? "No orders yet. Share your shop link to get your first order." : "No orders here."}</p>
        </div>
      ) : null}
      <ul className="order-list">
        {(orders ?? []).map((o) => {
          const expanded = open === o.id;
          const wa = whatsappDigits(o.customerPhone);
          return (
            <li key={o.id} className={`order ${expanded ? "order-open" : ""}`}>
              <button type="button" className="order-summary" onClick={() => setOpen(expanded ? null : o.id)}
                aria-expanded={expanded}>
                <span className="order-number">#{o.orderNumber}</span>
                <span className="order-who">
                  <strong>{o.customerName}</strong>
                  <small>{new Date(o.createdAt).toLocaleString("en-ZA", { dateStyle: "medium", timeStyle: "short" })}</small>
                </span>
                <span className="order-total">{formatRands(o.totalCents)}</span>
                <StatusBadge tone={tone(o.status)}>{o.statusLabel}</StatusBadge>
              </button>
              {expanded ? (
                <div className="order-detail">
                  <table className="order-items">
                    <tbody>
                      {o.items.map((i, idx) => (
                        <tr key={idx}>
                          <td>{i.quantity} × {i.name}</td>
                          <td>{formatRands(i.lineTotalCents)}</td>
                        </tr>
                      ))}
                      {o.deliveryCents > 0 ? (
                        <tr>
                          <td>Delivery</td>
                          <td>{formatRands(o.deliveryCents)}</td>
                        </tr>
                      ) : null}
                      <tr className="order-items-total">
                        <td>Total</td>
                        <td>{formatRands(o.totalCents)}</td>
                      </tr>
                    </tbody>
                  </table>
                  <dl className="order-facts">
                    <dt>Payment</dt>
                    <dd>
                      {o.paymentMethod === "EFT" ? (
                        <>EFT, reference <strong>{o.paymentReference}</strong>. Check your bank for this payment before you send the order.</>
                      ) : (
                        "Cash on " + (o.fulfilment === "DELIVERY" ? "delivery" : "collection")
                      )}
                    </dd>
                    <dt>{o.fulfilment === "DELIVERY" ? "Deliver to" : "Collection"}</dt>
                    <dd>{o.fulfilment === "DELIVERY" ? o.deliveryAddress : "The customer will collect"}</dd>
                    <dt>Phone</dt>
                    <dd><a href={`tel:${o.customerPhone}`}>{o.customerPhone}</a></dd>
                    {o.customerEmail ? (
                      <>
                        <dt>Email</dt>
                        <dd><a href={`mailto:${o.customerEmail}`}>{o.customerEmail}</a></dd>
                      </>
                    ) : null}
                    {o.note ? (
                      <>
                        <dt>Note</dt>
                        <dd className="ws-prose">{o.note}</dd>
                      </>
                    ) : null}
                  </dl>
                  <div className="panel-actions">
                    {o.nextStatuses.map((s) => (
                      <Button key={s} variant={s === "CANCELLED" ? "ghost" : s === o.nextStatuses[0] ? "primary" : "secondary"}
                        disabled={busy === o.id} onClick={() => move(o, s)}>
                        {ACTION_LABEL[s]}
                      </Button>
                    ))}
                    {wa ? (
                      <a className="btn btn-secondary" href={`https://wa.me/${wa}?text=${encodeURIComponent(
                        `Hi ${o.customerName}, this is about your order ${o.orderNumber}.`)}`}>
                        WhatsApp the customer
                      </a>
                    ) : null}
                  </div>
                </div>
              ) : null}
            </li>
          );
        })}
      </ul>
    </section>
  );
}
