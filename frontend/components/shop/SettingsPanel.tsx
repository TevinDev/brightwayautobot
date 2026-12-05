"use client";

import { FormEvent, useState } from "react";
import {
  formatRands,
  parseRands,
  removeBankDetails,
  saveBankDetails,
  saveShopSettings,
  type ShopOverview,
} from "@/lib/api";
import { Alert, Button, Field, Select, StatusBadge } from "@/components/ui";
import { ACCOUNT_TYPES, SA_BANKS, accountTypeLabel } from "./banks";

type Props = { businessId: string; shop: ShopOverview; onChange: (shop: ShopOverview) => void };

export default function SettingsPanel({ businessId, shop, onChange }: Props) {
  return (
    <div className="shop-settings">
      <BankCard businessId={businessId} shop={shop} onChange={onChange} />
      <OptionsCard businessId={businessId} shop={shop} onChange={onChange} />
    </div>
  );
}

// ---- bank details ----

function BankCard({ businessId, shop, onChange }: Props) {
  const bank = shop.bank;
  const [editing, setEditing] = useState(!bank.configured);
  const [removing, setRemoving] = useState(false);
  const [bankName, setBankName] = useState(bank.configured ? bank.bankName : "");
  const [branchCode, setBranchCode] = useState(bank.configured ? bank.branchCode : "");
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  function chooseBank(name: string) {
    setBankName(name);
    const known = SA_BANKS.find((b) => b.name === name);
    if (known) setBranchCode(known.branchCode);
  }

  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await saveBankDetails(businessId, {
        bankName,
        accountHolder: String(f.get("accountHolder") ?? ""),
        accountNumber: String(f.get("accountNumber") ?? ""),
        branchCode,
        accountType: String(f.get("accountType") ?? ""),
        password: String(f.get("password") ?? ""),
      });
      onChange(updated);
      setEditing(false);
      setNotice("Your bank details are saved. We've emailed you to confirm the change.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "We couldn't save your bank details.");
    } finally {
      setBusy(false);
    }
  }

  async function remove(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const updated = await removeBankDetails(businessId, String(new FormData(e.currentTarget).get("password") ?? ""));
      onChange(updated);
      setRemoving(false);
      setEditing(true);
      setBankName("");
      setBranchCode("");
      setNotice("Your bank details are removed. Customers can no longer pay by EFT.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "We couldn't remove your bank details.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel">
      <div className="panel-head">
        <h2 className="panel-title">Your bank account</h2>
        {bank.configured ? <StatusBadge tone="ok">Ready for EFT</StatusBadge> : <StatusBadge tone="warn">Not added yet</StatusBadge>}
      </div>
      <p className="panel-text">
        Customers pay straight into this account by EFT, using their order number as the reference. Brightway never
        touches the money.
      </p>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {notice ? <Alert kind="success">{notice}</Alert> : null}

      {bank.configured && !editing ? (
        <>
          <dl className="bank-summary">
            <dt>Bank</dt>
            <dd>{bank.bankName}</dd>
            <dt>Account holder</dt>
            <dd>{bank.accountHolder}</dd>
            <dt>Account number</dt>
            <dd>{bank.accountNumberMasked}</dd>
            <dt>Branch code</dt>
            <dd>{bank.branchCode}</dd>
            <dt>Account type</dt>
            <dd>{accountTypeLabel(bank.accountType)}</dd>
          </dl>
          {shop.bankHistory.length > 0 ? (
            <p className="field-help">
              Last changed {new Date(shop.bankHistory[0].at).toLocaleString("en-ZA")}.
            </p>
          ) : null}
          {removing ? (
            <form onSubmit={remove} className="confirm-box">
              <Field label="Enter your password to remove these details" name="password" id="remove-password"
                type="password" autoComplete="current-password" required />
              <div className="panel-actions">
                <Button type="submit" disabled={busy}>{busy ? "Removing…" : "Remove bank details"}</Button>
                <Button type="button" variant="ghost" onClick={() => setRemoving(false)}>Cancel</Button>
              </div>
            </form>
          ) : (
            <div className="panel-actions">
              <Button variant="secondary" onClick={() => setEditing(true)}>Change bank details</Button>
              <Button variant="ghost" onClick={() => setRemoving(true)}>Remove</Button>
            </div>
          )}
        </>
      ) : (
        <form onSubmit={save} autoComplete="off">
          <Select label="Bank" name="bankName" id="bank-name" required value={SA_BANKS.some((b) => b.name === bankName) ? bankName : bankName ? "__other" : ""}
            onChange={(e) => (e.target.value === "__other" ? setBankName(" ") : chooseBank(e.target.value))}>
            <option value="" disabled>Choose your bank</option>
            {SA_BANKS.map((b) => (
              <option key={b.name} value={b.name}>{b.name}</option>
            ))}
            <option value="__other">Another bank</option>
          </Select>
          {bankName && !SA_BANKS.some((b) => b.name === bankName) ? (
            <Field label="Bank name" id="bank-other" value={bankName.trim()} maxLength={80} required
              onChange={(e) => setBankName(e.target.value)} />
          ) : null}
          <Field label="Account holder name" name="accountHolder" id="account-holder" maxLength={120} required
            defaultValue={bank.configured ? bank.accountHolder : ""}
            help="Exactly as your bank shows it, for example your name or your company's name." />
          <Field label="Account number" name="accountNumber" id="account-number" inputMode="numeric" maxLength={20} required
            placeholder={bank.configured ? `Current: ${bank.accountNumberMasked}` : ""} />
          <Field label="Branch code" id="branch-code" inputMode="numeric" maxLength={6} required value={branchCode}
            onChange={(e) => setBranchCode(e.target.value.replace(/\D/g, ""))}
            help="We fill in your bank's universal branch code. Check it with your bank if you're not sure." />
          <Select label="Account type" name="accountType" id="account-type" required
            defaultValue={bank.configured ? bank.accountType : ""}>
            <option value="" disabled>Choose the account type</option>
            {ACCOUNT_TYPES.map((t) => (
              <option key={t.value} value={t.value}>{t.label}</option>
            ))}
          </Select>
          <Field label="Your Brightway password" name="password" id="bank-password" type="password"
            autoComplete="current-password" required
            help="We ask for your password so nobody else can send your customers' money to another account." />
          <div className="panel-actions">
            <Button type="submit" disabled={busy}>{busy ? "Saving…" : "Save bank details"}</Button>
            {bank.configured ? (
              <Button type="button" variant="ghost" onClick={() => setEditing(false)}>Cancel</Button>
            ) : null}
          </div>
        </form>
      )}
    </section>
  );
}

// ---- collection, delivery and payment ----

function OptionsCard({ businessId, shop, onChange }: Props) {
  const f = shop.fulfilment;
  const [collection, setCollection] = useState(f.collection);
  const [collectionNote, setCollectionNote] = useState(f.collectionNote ?? "");
  const [delivery, setDelivery] = useState(f.delivery);
  const [deliveryFee, setDeliveryFee] = useState(f.deliveryFeeCents ? (f.deliveryFeeCents / 100).toFixed(2) : "");
  const [deliveryNote, setDeliveryNote] = useState(f.deliveryNote ?? "");
  const [minOrder, setMinOrder] = useState(f.minOrderCents ? (f.minOrderCents / 100).toFixed(2) : "");
  const [eft, setEft] = useState(shop.payment.eft);
  const [cash, setCash] = useState(shop.payment.cash);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function save(e: FormEvent) {
    e.preventDefault();
    const fee = deliveryFee.trim() ? parseRands(deliveryFee) : 0;
    const min = minOrder.trim() ? parseRands(minOrder) : 0;
    if (fee === null || min === null) {
      setError("Please enter amounts like 30 or 30.00.");
      return;
    }
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await saveShopSettings(businessId, {
        enabled: shop.enabled,
        collectionEnabled: collection,
        collectionNote,
        deliveryEnabled: delivery,
        deliveryFeeCents: fee,
        deliveryNote,
        minOrderCents: min,
        eftEnabled: eft,
        cashEnabled: cash,
      });
      onChange(updated);
      setNotice("Saved.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "We couldn't save these settings.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel">
      <h2 className="panel-title">Collection, delivery and payment</h2>
      {error ? <Alert kind="error">{error}</Alert> : null}
      {notice ? <Alert kind="success">{notice}</Alert> : null}
      <form onSubmit={save}>
        <p className="form-section-title">How customers get their order</p>
        <label className="check">
          <input type="checkbox" checked={collection} onChange={(e) => setCollection(e.target.checked)} />
          <span>Customers can collect</span>
        </label>
        {collection ? (
          <Field label="Collection details (optional)" id="collection-note" value={collectionNote} maxLength={240}
            placeholder="e.g. Collect from 12 Vilakazi St, Mon to Sat 8am to 5pm" onChange={(e) => setCollectionNote(e.target.value)} />
        ) : null}
        <label className="check">
          <input type="checkbox" checked={delivery} onChange={(e) => setDelivery(e.target.checked)} />
          <span>We deliver</span>
        </label>
        {delivery ? (
          <div className="field-row">
            <Field label="Delivery fee (R)" id="delivery-fee" inputMode="decimal" value={deliveryFee} placeholder="0.00"
              onChange={(e) => setDeliveryFee(e.target.value)} />
            <Field label="Where you deliver (optional)" id="delivery-note" value={deliveryNote} maxLength={240}
              placeholder="e.g. Soweto and Johannesburg CBD" onChange={(e) => setDeliveryNote(e.target.value)} />
          </div>
        ) : null}
        <Field label="Minimum order (R, optional)" id="min-order" inputMode="decimal" value={minOrder} placeholder="0.00"
          onChange={(e) => setMinOrder(e.target.value)} />

        <p className="form-section-title">How customers pay you</p>
        <label className={`check ${shop.bank.configured ? "" : "check-disabled"}`}>
          <input type="checkbox" checked={eft} disabled={!shop.bank.configured} onChange={(e) => setEft(e.target.checked)} />
          <span>
            EFT into my bank account
            {!shop.bank.configured ? <small> Add your bank account first.</small> : null}
          </span>
        </label>
        <label className="check">
          <input type="checkbox" checked={cash} onChange={(e) => setCash(e.target.checked)} />
          <span>Cash on collection or delivery</span>
        </label>
        <p className="field-help">
          {f.minOrderCents > 0 ? `Current minimum order: ${formatRands(f.minOrderCents)}. ` : ""}
          Card payments aren&apos;t available yet.
        </p>
        <div className="panel-actions">
          <Button type="submit" disabled={busy}>{busy ? "Saving…" : "Save settings"}</Button>
        </div>
      </form>
    </section>
  );
}
