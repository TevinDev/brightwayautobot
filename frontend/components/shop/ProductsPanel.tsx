"use client";

import { FormEvent, useEffect, useRef, useState } from "react";
import {
  createProduct,
  fetchAssetObjectUrl,
  formatRands,
  parseRands,
  removeProduct,
  updateProduct,
  uploadWebsiteImage,
  type Product,
  type ProductInput,
} from "@/lib/api";
import { Alert, Button, Field, StatusBadge } from "@/components/ui";

const MAX_IMAGES = 6;

type Props = { businessId: string; products: Product[]; onChange: (products: Product[]) => void };

/** Loads owner-only pictures with the signed-in fetch and caches the object URLs. */
function useImages(businessId: string, ids: string[]) {
  const [urls, setUrls] = useState<Record<string, string>>({});
  const loading = useRef(new Set<string>());
  useEffect(() => {
    for (const id of ids) {
      if (urls[id] || loading.current.has(id)) continue;
      loading.current.add(id);
      fetchAssetObjectUrl(businessId, id).then((url) => url && setUrls((m) => ({ ...m, [id]: url })));
    }
  }, [businessId, ids, urls]);
  return urls;
}

export default function ProductsPanel({ businessId, products, onChange }: Props) {
  const [editing, setEditing] = useState<Product | "new" | null>(products.length === 0 ? "new" : null);
  const [error, setError] = useState<string | null>(null);
  const urls = useImages(businessId, products.flatMap((p) => p.imageAssetIds.slice(0, 1)));

  async function toggleStock(p: Product) {
    setError(null);
    try {
      const saved = await updateProduct(businessId, p.id, { ...p, inStock: !p.inStock });
      onChange(products.map((x) => (x.id === p.id ? saved : x)));
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't change that.");
    }
  }

  async function remove(p: Product) {
    if (!window.confirm(`Remove ${p.name} from your shop?`)) return;
    setError(null);
    try {
      await removeProduct(businessId, p.id);
      onChange(products.filter((x) => x.id !== p.id));
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't remove that product.");
    }
  }

  if (editing) {
    return (
      <ProductForm
        businessId={businessId}
        product={editing === "new" ? null : editing}
        onCancel={products.length > 0 ? () => setEditing(null) : undefined}
        onSaved={(saved) => {
          onChange(editing === "new" ? [...products, saved] : products.map((x) => (x.id === saved.id ? saved : x)));
          setEditing(null);
        }}
      />
    );
  }

  return (
    <section className="panel">
      <div className="panel-head">
        <h2 className="panel-title">Products</h2>
        <Button onClick={() => setEditing("new")}>Add a product</Button>
      </div>
      {error ? <Alert kind="error">{error}</Alert> : null}
      <ul className="product-list">
        {products.map((p) => {
          const img = p.imageAssetIds[0] ? urls[p.imageAssetIds[0]] : undefined;
          return (
            <li key={p.id} className="product-row">
              <span className="product-thumb">
                {/* eslint-disable-next-line @next/next/no-img-element */}
                {img ? <img src={img} alt="" /> : <span aria-hidden="true">No picture</span>}
              </span>
              <span className="product-info">
                <strong>{p.name}</strong>
                <span>
                  {formatRands(p.priceCents)}
                  {p.category ? ` · ${p.category}` : ""}
                </span>
              </span>
              <StatusBadge tone={p.inStock ? "ok" : "neutral"}>{p.inStock ? "In stock" : "Sold out"}</StatusBadge>
              <span className="product-actions">
                <Button variant="ghost" onClick={() => toggleStock(p)}>{p.inStock ? "Mark sold out" : "Back in stock"}</Button>
                <Button variant="secondary" onClick={() => setEditing(p)}>Edit</Button>
                <Button variant="ghost" onClick={() => remove(p)} aria-label={`Remove ${p.name}`}>Remove</Button>
              </span>
            </li>
          );
        })}
      </ul>
    </section>
  );
}

function ProductForm({
  businessId,
  product,
  onSaved,
  onCancel,
}: {
  businessId: string;
  product: Product | null;
  onSaved: (p: Product) => void;
  onCancel?: () => void;
}) {
  const [name, setName] = useState(product?.name ?? "");
  const [price, setPrice] = useState(product ? (product.priceCents / 100).toFixed(2) : "");
  const [category, setCategory] = useState(product?.category ?? "");
  const [description, setDescription] = useState(product?.description ?? "");
  const [inStock, setInStock] = useState(product?.inStock ?? true);
  const [images, setImages] = useState<string[]>(product?.imageAssetIds ?? []);
  const [uploading, setUploading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const urls = useImages(businessId, images);

  async function upload(files: FileList | null) {
    if (!files) return;
    setUploading(true);
    setError(null);
    try {
      const added: string[] = [];
      for (const file of Array.from(files).slice(0, MAX_IMAGES - images.length)) {
        added.push((await uploadWebsiteImage(businessId, file)).assetId);
      }
      setImages((current) => [...current, ...added]);
    } catch (e) {
      setError(e instanceof Error ? e.message : "We couldn't upload that picture.");
    } finally {
      setUploading(false);
    }
  }

  async function save(e: FormEvent) {
    e.preventDefault();
    const cents = parseRands(price);
    if (cents === null) {
      setError("Please enter a price, for example 49.99.");
      return;
    }
    const input: ProductInput = { name, priceCents: cents, category, description, inStock, imageAssetIds: images };
    setBusy(true);
    setError(null);
    try {
      onSaved(product ? await updateProduct(businessId, product.id, input) : await createProduct(businessId, input));
    } catch (err) {
      setError(err instanceof Error ? err.message : "We couldn't save this product.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel">
      <h2 className="panel-title">{product ? `Edit ${product.name}` : "Add a product"}</h2>
      {error ? <Alert kind="error">{error}</Alert> : null}
      <form onSubmit={save}>
        <Field label="Product name" id="product-name" value={name} maxLength={120} required
          placeholder="e.g. Beef stew with rice" onChange={(e) => setName(e.target.value)} />
        <div className="field-row">
          <Field label="Price (R)" id="product-price" inputMode="decimal" value={price} required placeholder="0.00"
            onChange={(e) => setPrice(e.target.value)} />
          <Field label="Category (optional)" id="product-category" value={category} maxLength={60}
            placeholder="e.g. Meals" onChange={(e) => setCategory(e.target.value)} />
        </div>
        <label className="field">
          <span className="field-label">Description (optional)</span>
          <textarea className="field-input" value={description} maxLength={1000}
            onChange={(e) => setDescription(e.target.value)} />
        </label>
        <div className="field">
          <span className="field-label">Pictures</span>
          <div className="thumb-row">
            {images.map((id) => (
              <div className="thumb" key={id}>
                {/* eslint-disable-next-line @next/next/no-img-element */}
                {urls[id] ? <img src={urls[id]} alt="" /> : null}
                <button type="button" aria-label="Remove picture" onClick={() => setImages((l) => l.filter((x) => x !== id))}>×</button>
              </div>
            ))}
          </div>
          {images.length < MAX_IMAGES ? (
            <label className="btn btn-secondary file-button">
              {uploading ? "Uploading…" : images.length ? "Add another picture" : "Choose pictures"}
              <input type="file" accept="image/png,image/jpeg,image/webp" multiple className="visually-hidden"
                onChange={(e) => upload(e.target.files)} />
            </label>
          ) : null}
          <span className="field-help">Up to {MAX_IMAGES} pictures, each under 5MB. The first one is shown in your shop.</span>
        </div>
        <label className="check">
          <input type="checkbox" checked={inStock} onChange={(e) => setInStock(e.target.checked)} />
          <span>In stock</span>
        </label>
        <div className="panel-actions">
          <Button type="submit" disabled={busy || uploading}>{busy ? "Saving…" : product ? "Save changes" : "Add product"}</Button>
          {onCancel ? <Button type="button" variant="ghost" onClick={onCancel}>Cancel</Button> : null}
        </div>
      </form>
    </section>
  );
}
