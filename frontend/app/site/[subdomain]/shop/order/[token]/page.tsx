import type { Metadata } from "next";
import { notFound } from "next/navigation";
import CopyButton from "@/components/site/CopyButton";
import { WebsiteHeader, siteStyle, whatsappDigits } from "@/components/site/SiteRenderer";
import { loadConfirmation, loadSite, siteBase, siteImageUrl } from "@/lib/shop-public";
import { rands } from "@/lib/shop-types";

export const dynamic = "force-dynamic";

// Contains bank details and the shopper's order: never indexed, never cached.
export const metadata: Metadata = { title: "Your order", robots: { index: false, follow: false } };

const ACCOUNT_TYPES: Record<string, string> = {
  CHEQUE: "Cheque / current",
  SAVINGS: "Savings",
  TRANSMISSION: "Transmission",
  BUSINESS: "Business",
};

export default async function OrderConfirmationPage({ params }: { params: { subdomain: string; token: string } }) {
  const [site, order] = await Promise.all([loadSite(params.subdomain), loadConfirmation(params.subdomain, params.token)]);
  if (!site || !order) notFound();
  const base = siteBase(site.subdomain);
  const wa = whatsappDigits(order.businessWhatsapp);
  const bank = order.bank;
  const message = `Hi ${order.businessName}, this is ${order.customerName} about order ${order.orderNumber}.`;

  return (
    <div className="ws" style={siteStyle(site)}>
      <WebsiteHeader site={site} imageUrl={siteImageUrl(site.subdomain)} homeHref={base || "/"} shopHref={`${base}/shop`} />
      <main className="confirm">
        <div className="confirm-hero">
          <span className="confirm-tick" aria-hidden="true">✓</span>
          <h1>Thank you, {order.customerName.split(" ")[0]}</h1>
          <p>
            Your order number is <strong>{order.orderNumber}</strong>.
            {bank ? " Pay by EFT using the details below to confirm your order." : ""}
          </p>
        </div>

        {bank ? (
          <section className="confirm-card confirm-pay">
            <h2>Pay by EFT</h2>
            <p>
              Pay <strong>{rands(bank.amountCents)}</strong> into {order.businessName}&apos;s bank account. Use the reference
              exactly as shown so they can match your payment.
            </p>
            <dl className="pay-details">
              {(
                [
                  ["Bank", bank.bankName, false],
                  ["Account holder", bank.accountHolder, false],
                  ["Account number", bank.accountNumber, true],
                  ["Branch code", bank.branchCode, true],
                  ["Account type", ACCOUNT_TYPES[bank.accountType] ?? bank.accountType, false],
                  ["Reference", bank.reference, true],
                  ["Amount", rands(bank.amountCents), false],
                ] as [string, string, boolean][]
              ).map(([label, value, copy]) => (
                <div key={label} className={label === "Reference" ? "pay-row pay-ref" : "pay-row"}>
                  <dt>{label}</dt>
                  <dd>
                    <span>{value}</span>
                    {copy ? <CopyButton value={value} label={label.toLowerCase()} /> : null}
                  </dd>
                </div>
              ))}
            </dl>
            <p className="confirm-note">
              The business will start on your order once the money reaches their account. Keep this page or your email
              for the details.
            </p>
          </section>
        ) : (
          <section className="confirm-card">
            <h2>Pay cash</h2>
            <p>
              Please have <strong>{rands(order.totalCents)}</strong> ready when you{" "}
              {order.fulfilment === "DELIVERY" ? "receive your order" : "collect your order"}.
            </p>
          </section>
        )}

        <section className="confirm-card">
          <h2>Your order</h2>
          <table className="confirm-items">
            <tbody>
              {order.items.map((i, idx) => (
                <tr key={idx}>
                  <td>{i.quantity} × {i.name}</td>
                  <td>{rands(i.lineTotalCents)}</td>
                </tr>
              ))}
              {order.deliveryCents > 0 ? (
                <tr>
                  <td>Delivery</td>
                  <td>{rands(order.deliveryCents)}</td>
                </tr>
              ) : null}
              <tr className="total">
                <td>Total</td>
                <td>{rands(order.totalCents)}</td>
              </tr>
            </tbody>
          </table>
          <p className="confirm-note">
            {order.fulfilment === "DELIVERY" ? `Delivery to: ${order.deliveryAddress}.` : "You'll collect this order."} Status:{" "}
            {order.statusLabel}.
          </p>
        </section>

        <div className="confirm-actions">
          {wa ? (
            <a className="ws-btn" href={`https://wa.me/${wa}?text=${encodeURIComponent(message)}`}>
              Message {order.businessName} on WhatsApp
            </a>
          ) : order.businessPhone ? (
            <a className="ws-btn" href={`tel:${order.businessPhone.replace(/[^\d+]/g, "")}`}>Call {order.businessName}</a>
          ) : null}
          <a className="ws-btn ws-btn-outline" href={`${base}/shop`}>Back to the shop</a>
        </div>
      </main>
      <footer className="ws-footer">© {site.business.name}</footer>
    </div>
  );
}
