// Public shop types and URLs. Safe to import from server and client components.

export const API = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";

export type PublicProduct = {
  id: string;
  name: string;
  description?: string | null;
  category?: string | null;
  priceCents: number;
  imageAssetIds: string[];
  inStock: boolean;
};

export type Catalogue = {
  businessName: string;
  currency: "ZAR";
  products: PublicProduct[];
  fulfilment: {
    collection: boolean;
    collectionNote?: string | null;
    delivery: boolean;
    deliveryFeeCents: number;
    deliveryNote?: string | null;
    minOrderCents: number;
  };
  payment: { eft: boolean; cash: boolean };
};

export type Confirmation = {
  token: string;
  orderNumber: number;
  status: string;
  statusLabel: string;
  createdAt: string;
  customerName: string;
  fulfilment: "COLLECTION" | "DELIVERY";
  deliveryAddress?: string | null;
  paymentMethod: "EFT" | "CASH";
  paymentReference: string;
  subtotalCents: number;
  deliveryCents: number;
  totalCents: number;
  items: { name: string; quantity: number; unitPriceCents: number; lineTotalCents: number }[];
  businessName: string;
  businessWhatsapp?: string | null;
  businessPhone?: string | null;
  bank?: {
    bankName: string;
    accountHolder: string;
    accountNumber: string;
    branchCode: string;
    accountType: string;
    reference: string;
    amountCents: number;
  };
};

export function productImageUrl(subdomain: string, assetId: string) {
  return `${API}/api/v1/public/shops/${encodeURIComponent(subdomain)}/images/${assetId}`;
}

export function rands(cents: number) {
  return "R" + (cents / 100).toLocaleString("en-ZA", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}
