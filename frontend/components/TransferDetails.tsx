"use client";

import { useState } from "react";
import { formatRandsShort, type BankDetails } from "@/lib/api";
import { Button } from "@/components/ui";
import { Icon } from "@/components/icons";

/**
 * Bank details and the customer's own payment reference. Nothing is approved until staff see the money in the
 * bank account and confirm it, so the text says what happens next.
 */
export function TransferDetails({
  amountCents,
  bankDetails: d,
  whatHappens = "We switch your plan on as soon as the money reflects in our account, usually within one working day.",
  onClose,
}: {
  amountCents: number;
  bankDetails: BankDetails;
  whatHappens?: string;
  onClose?: () => void;
}) {
  const rows: [string, string | undefined, boolean][] = [
    ["Amount", formatRandsShort(amountCents), false],
    ["Bank", d.bankName, false],
    ["Account name", d.accountName, false],
    ["Account number", d.accountNumber, true],
    ["Account type", d.accountType, false],
    ["Branch code", d.branchCode, true],
  ];
  return (
    <section className="panel transfer" role="region" aria-labelledby="transfer-title">
      <div className="panel-head">
        <h2 className="panel-title" id="transfer-title">Pay by bank transfer (EFT)</h2>
        {onClose ? <Button variant="ghost" onClick={onClose}>Close</Button> : null}
      </div>
      <p className="panel-text">
        Pay the amount below from your own bank and use <strong>your reference exactly as shown</strong>. It is how we
        know the payment is yours. {whatHappens}
      </p>
      <div className="transfer-ref">
        <span>Your payment reference</span>
        <strong>{d.reference}</strong>
        <CopyValue value={d.reference} label="payment reference" />
      </div>
      <dl className="transfer-rows">
        {rows.map(([label, value, copy]) =>
          value ? (
            <div key={label}>
              <dt>{label}</dt>
              <dd>
                <span>{value}</span>
                {copy ? <CopyValue value={value} label={label.toLowerCase()} /> : null}
              </dd>
            </div>
          ) : null,
        )}
      </dl>
      <p className="panel-meta">
        This reference is yours and never changes. Save Brightway as a beneficiary with it and use it for every payment.
      </p>
    </section>
  );
}

function CopyValue({ value, label }: { value: string; label: string }) {
  const [copied, setCopied] = useState(false);
  return (
    <button
      type="button"
      className="copy-chip"
      aria-label={copied ? `Copied ${label}` : `Copy ${label}`}
      onClick={() =>
        navigator.clipboard?.writeText(value).then(() => {
          setCopied(true);
          setTimeout(() => setCopied(false), 2000);
        })
      }
    >
      <Icon name={copied ? "check" : "copy"} size={15} />
      {copied ? "Copied" : "Copy"}
    </button>
  );
}
