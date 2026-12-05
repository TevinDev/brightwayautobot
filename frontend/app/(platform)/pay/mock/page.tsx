"use client";

import { Suspense, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { errorMessage, formatRands, getTestPayment, settleTestPayment } from "@/lib/api";
import { Alert, Button, Card, Loading } from "@/components/ui";

type Payment = { amountCents: number; description: string; status: string; purpose?: string };

function MockCheckout() {
  const paymentId = useSearchParams().get("payment");
  const [payment, setPayment] = useState<Payment | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!paymentId) {
      setError("This payment link is not complete.");
      return;
    }
    getTestPayment(paymentId).then(setPayment).catch((e: unknown) => setError(errorMessage(e)));
  }, [paymentId]);

  async function finish(paid: boolean) {
    setBusy(true);
    setError(null);
    try {
      setPayment(await settleTestPayment(paymentId!, paid));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  if (!payment && !error) return <Loading label="Opening checkout…" />;

  return (
    <div className="app-page">
      <Card>
        <h2>Test checkout</h2>
        <Alert kind="info">This is a practice page. No real money is taken.</Alert>
        {error ? <Alert kind="error">{error}</Alert> : null}
        {payment ? (
          <>
            <p>
              {payment.description}: <strong>{formatRands(payment.amountCents)}</strong>
            </p>
            {payment.status === "PENDING" ? (
              <div className="panel-actions">
                <Button disabled={busy} onClick={() => finish(true)}>
                  Pretend I paid
                </Button>
                <Button variant="secondary" disabled={busy} onClick={() => finish(false)}>
                  Pretend it failed
                </Button>
              </div>
            ) : (
              <>
                <Alert kind={payment.status === "PAID" ? "success" : "error"}>
                  {payment.status === "PAID"
                    ? payment.purpose === "DOMAIN"
                      ? "Payment received. We are setting up your domain."
                      : "Payment received. Your plan is active."
                    : "The payment did not go through."}
                </Alert>
                <Link href={payment.purpose === "DOMAIN" ? "/domain" : "/billing"} className="btn btn-primary">
                  {payment.purpose === "DOMAIN" ? "Back to my domain" : "Back to my plan"}
                </Link>
              </>
            )}
          </>
        ) : null}
      </Card>
    </div>
  );
}

export default function MockCheckoutPage() {
  return (
    <Suspense fallback={<Loading label="Opening checkout…" />}>
      <MockCheckout />
    </Suspense>
  );
}
