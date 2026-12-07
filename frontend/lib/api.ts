"use client";
import { API_BASE_URL } from "@/lib/api-base";

const API = API_BASE_URL;

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public fieldErrors?: { field: string; message: string }[],
  ) {
    super(message);
  }
}

let accessToken: string | null = null;

export function setAccessToken(token: string | null) {
  accessToken = token;
}

export function getAccessToken() {
  return accessToken;
}

async function refreshTokens(): Promise<boolean> {
  const res = await fetch(`${API}/api/v1/auth/refresh`, {
    method: "POST",
    credentials: "include",
  });
  if (!res.ok) return false;
  const body = await res.json();
  accessToken = body.accessToken;
  return true;
}

export async function api<T = unknown>(
  path: string,
  init: RequestInit = {},
  retry = true,
): Promise<T> {
  const res = await fetch(`${API}${path}`, {
    ...init,
    // Public routes answer any origin without credentials, so the browser rejects them if cookies are sent.
    credentials: path.startsWith("/api/v1/public/") ? "omit" : "include",
    headers: {
      "Content-Type": "application/json",
      ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
      ...(init.headers || {}),
    },
  });

  if (res.status === 401 && retry && !path.startsWith("/api/v1/auth/")) {
    const refreshed = await refreshTokens();
    if (refreshed) return api<T>(path, init, false);
    if (typeof window !== "undefined") {
      window.location.href = "/login";
    }
    throw new ApiError(401, "UNAUTHORIZED", "Please log in again.");
  }

  if (!res.ok) {
    let body: { code?: string; message?: string; fieldErrors?: { field: string; message: string }[] } = {};
    try {
      body = await res.json();
    } catch {
      /* no body */
    }
    throw new ApiError(res.status, body.code || "ERROR", body.message || "Something went wrong. Please try again.", body.fieldErrors);
  }
  if (res.status === 204) return undefined as T;
  return res.json();
}

// ---- auth helpers ----

export async function register(input: {
  email: string;
  phone: string;
  fullName: string;
  password: string;
  businessName: string;
  businessCategory: string;
  whatsappNumber?: string;
  acceptTerms: boolean;
}) {
  /** verificationRequired is "false" when the team has switched email confirmation off. */
  return api<{ message: string; email?: string; verificationRequired?: "true" | "false" }>("/api/v1/auth/register", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function verifyEmail(token: string) {
  return api<{ message: string }>("/api/v1/auth/verify-email", {
    method: "POST",
    body: JSON.stringify({ token }),
  });
}

export async function forgotPassword(email: string) {
  return api<{ message: string }>("/api/v1/auth/forgot-password", {
    method: "POST",
    body: JSON.stringify({ email }),
  });
}

export async function resetPassword(token: string, newPassword: string) {
  return api<{ message: string }>("/api/v1/auth/reset-password", {
    method: "POST",
    body: JSON.stringify({ token, newPassword }),
  });
}

export async function resendVerification(email: string) {
  return api<{ message: string }>("/api/v1/auth/resend-verification", {
    method: "POST",
    body: JSON.stringify({ email }),
  });
}

export async function login(email: string, password: string, totpCode?: string) {
  const result = await api<{ accessToken: string }>("/api/v1/auth/login", {
    method: "POST",
    body: JSON.stringify({ email, password, ...(totpCode ? { totpCode } : {}) }),
  });
  accessToken = result.accessToken;
  return result;
}

export async function logout() {
  try {
    await api("/api/v1/auth/logout", { method: "POST" });
  } finally {
    accessToken = null;
    if (typeof window !== "undefined") {
      window.location.href = "/";
    }
  }
}

export async function getMe() {
  return api<{
    id: string;
    email: string;
    fullName: string;
    /** CUSTOMER, or a Brightway team role. */
    role: "CUSTOMER" | "SUPPORT" | "FINANCE" | "ADMIN";
    onboarding: { currentStep: string; completed: boolean };
    businesses: { id: string; name: string; category: string }[];
    /** Whether this account can add another website now, and if not, why. */
    addWebsite: { allowed: boolean; reason: string | null; websites: number };
    /** Parts of the app the Brightway team has switched on (Admin > Settings). */
    features?: { businessEmail: boolean };
  }>("/api/v1/me");
}

// ---- my account ----
export type Account = {
  email: string;
  /** A new address waiting to be confirmed from its inbox. */
  pendingEmail?: string | null;
  fullName: string;
  phone?: string | null;
  role: "CUSTOMER" | "SUPPORT" | "FINANCE" | "ADMIN";
  twoFactorEnabled: boolean;
  /** Brightway team accounts cannot turn two-step sign-in off. */
  twoFactorRequired: boolean;
};
export const getAccount = () => api<Account>("/api/v1/account");
export const updateProfile = (fullName: string, phone: string) =>
  api<Account>("/api/v1/account/profile", { method: "PUT", body: JSON.stringify({ fullName, phone }) });
/** Other devices are signed out; this tab keeps working with the new session the server returns. */
export async function changePassword(currentPassword: string, newPassword: string) {
  const r = await api<{ accessToken: string; message: string }>("/api/v1/account/password", {
    method: "POST",
    body: JSON.stringify({ currentPassword, newPassword }),
  });
  accessToken = r.accessToken;
  return r.message;
}
export const requestEmailChange = (newEmail: string, currentPassword: string) =>
  api<Account>("/api/v1/account/email", { method: "POST", body: JSON.stringify({ newEmail, currentPassword }) });
export const cancelEmailChange = () => api<Account>("/api/v1/account/email", { method: "DELETE" });
export const confirmEmailChange = (token: string) =>
  api<{ message: string }>("/api/v1/auth/confirm-email-change", { method: "POST", body: JSON.stringify({ token }) });
export const startTwoFactor = (currentPassword: string) =>
  api<{ secret: string; otpauthUri: string }>("/api/v1/account/two-factor/setup", {
    method: "POST",
    body: JSON.stringify({ currentPassword }),
  });
export const enableTwoFactor = (code: string) =>
  api<Account>("/api/v1/account/two-factor/enable", { method: "POST", body: JSON.stringify({ code }) });
export const disableTwoFactor = (currentPassword: string, code: string) =>
  api<Account>("/api/v1/account/two-factor/disable", { method: "POST", body: JSON.stringify({ currentPassword, code }) });
export type Notifications = { supportUnread: number; newEnquiries: number };
export const getNotifications = (businessId?: string | null) =>
  api<Notifications>(`/api/v1/me/notifications${businessId ? `?businessId=${encodeURIComponent(businessId)}` : ""}`);
/** Adds another website to the account. Needs a paid plan on the account (402 otherwise). */
export async function addWebsite(input: { businessName: string; businessCategory: string; whatsappNumber?: string }) {
  return api<{ id: string; name: string; category: string }>("/api/v1/businesses", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

// ---- brand starter ----

export type Palette = {
  id: string; name: string; primary: string; secondary: string;
  accent: string; ink: string; background: string;
};
export type FontPairing = {
  id: string; name: string; heading: string; body: string; mood: string;
};
export type LogoTemplateInfo = { code: string; name: string; structure: string };

export async function getStarterKit(businessId: string) {
  return api<{ palettes: Palette[]; fonts: FontPairing[]; templates: LogoTemplateInfo[] }>(
    `/api/v1/businesses/${businessId}/brand-starter`,
  );
}

export async function renderLogoPreview(
  businessId: string,
  templateCode: string,
  paletteId: string,
  fontId: string,
): Promise<string> {
  const res = await fetch(
    `${API}/api/v1/businesses/${businessId}/brand-starter/logo-preview`,
    {
      method: "POST",
      credentials: "include",
      headers: {
        "Content-Type": "application/json",
        ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
      },
      body: JSON.stringify({ templateCode, paletteId, fontId }),
    },
  );
  if (!res.ok) throw new ApiError(res.status, "ERROR", "We couldn't draw your logo preview. Please try again.");
  return res.text();
}

export type Brand = {
  version: number;
  paletteId: string | null;
  fontId: string | null;
  templateCode: string | null;
  logoAssetId: string | null;
};

export async function saveBrandFromTemplate(
  businessId: string,
  templateCode: string,
  paletteId: string,
  fontId: string,
) {
  return api<Brand>(`/api/v1/businesses/${businessId}/brand/logo-template`, {
    method: "POST",
    body: JSON.stringify({ templateCode, paletteId, fontId }),
  });
}

export async function uploadLogo(businessId: string, file: File) {
  const form = new FormData();
  form.append("file", file);
  const res = await fetch(
    `${API}/api/v1/businesses/${businessId}/brand/logo-upload`,
    {
      method: "POST",
      credentials: "include",
      headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
      body: form,
    },
  );
  if (!res.ok) {
    let body: { message?: string } = {};
    try { body = await res.json(); } catch { /* ignore */ }
    throw new ApiError(res.status, "ERROR", body.message || "We couldn't save that image.");
  }
  return res.json() as Promise<Brand>;
}

export async function updateLook(businessId: string, paletteId: string, fontId: string) {
  return api<Brand>(`/api/v1/businesses/${businessId}/brand/look`, {
    method: "PUT",
    body: JSON.stringify({ paletteId, fontId }),
  });
}

export async function revertBrand(businessId: string, version: number) {
  return api<Brand>(`/api/v1/businesses/${businessId}/brand/revert/${version}`, {
    method: "POST",
  });
}

export async function getBrand(businessId: string) {
  return api<Brand>(`/api/v1/businesses/${businessId}/brand`);
}

export async function getBrandVersions(businessId: string) {
  return api<{ version: number; createdAt: string | null }[]>(
    `/api/v1/businesses/${businessId}/brand/versions`,
  );
}

/**
 * Downloads the logo with the sign-in token. An <img src> or <a href> cannot send the Authorization header,
 * so the logo route would answer 401 and the picture would show as broken.
 */
export async function fetchLogo(businessId: string, format: "svg" | "png" = "svg", retry = true): Promise<Blob> {
  const res = await fetch(logoUrl(businessId, format), {
    credentials: "include",
    headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
  });
  if (res.status === 401 && retry && (await refreshTokens())) return fetchLogo(businessId, format, false);
  if (!res.ok) throw new ApiError(res.status, "ERROR", "We couldn't load your logo. Please try again.");
  return res.blob();
}

export function logoUrl(businessId: string, format: "svg" | "png" = "svg") {
  return `${API}/api/v1/businesses/${businessId}/brand/logo?format=${format}`;
}

export function errorMessage(err: unknown): string {
  if (err instanceof Error) return err.message;
  return "Something went wrong. Please try again.";
}

// ---- website engine ----

export type SectionView = {
  id: string;
  type: string;
  visible: boolean;
  content: Record<string, unknown>;
  updatedAt: string;
};

export type SiteView = {
  subdomain: string;
  template: { code: string; name: string };
  business: {
    name: string;
    description?: string | null;
    category: string;
    phone?: string | null;
    whatsapp?: string | null;
    email?: string | null;
    areaServed?: string | null;
    openingHours?: Record<string, string> | null;
  };
  brand?: {
    palette?: { primary: string; secondary: string; accent: string; ink: string; background: string };
    fonts?: { heading: string; body: string };
    logoAssetId?: string;
  } | null;
  pages: { path: string; title: string; sections: SectionView[] }[];
  assetIds: string[];
  status?: "DRAFT" | "PUBLISHED";
  publishedVersion?: number | null;
  publishedAt?: string | null;
  hasUnpublishedChanges?: boolean;
  suspended?: boolean;
  /** Whether the plan includes this website's look. If not, the live site stays up but new changes can't be published. */
  design?: { tier: DesignTierName; allowed: boolean; requiredPlan: string };
};

export type TemplateInfo = { code: string; name: string; categories: string[] };

export type BusinessDetails = {
  id: string;
  name: string;
  category: string;
  description?: string | null;
  whatsappNumber?: string | null;
  phoneNumber?: string | null;
  email?: string | null;
  areaServed?: string | null;
  openingHours?: Record<string, string> | null;
};

export const API_BASE = API;

export function publicImageUrl(subdomain: string, assetId: string) {
  return `${API}/api/v1/public/sites/${subdomain}/images/${assetId}`;
}

export async function listTemplates() {
  return api<TemplateInfo[]>("/api/v1/templates");
}

/** Resolves to null when the business has no website yet. */
export async function getWebsite(businessId: string): Promise<SiteView | null> {
  try {
    return await api<SiteView>(`/api/v1/businesses/${businessId}/website`);
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }
}

export async function createWebsite(businessId: string, templateCode: string) {
  return api<SiteView>(`/api/v1/businesses/${businessId}/website`, {
    method: "POST",
    body: JSON.stringify({ templateCode }),
  });
}

export async function saveSection(
  businessId: string,
  sectionId: string,
  update: { content?: Record<string, unknown>; visible?: boolean },
) {
  return api<SectionView>(`/api/v1/businesses/${businessId}/website/sections/${sectionId}`, {
    method: "PUT",
    body: JSON.stringify(update),
  });
}

export async function moveSection(businessId: string, sectionId: string, direction: "UP" | "DOWN") {
  return api<SiteView>(`/api/v1/businesses/${businessId}/website/sections/${sectionId}/move`, {
    method: "POST",
    body: JSON.stringify({ direction }),
  });
}

export async function checkAddress(businessId: string, name: string) {
  return api<{ available: boolean; reason?: string | null; suggestion?: string | null }>(
    `/api/v1/businesses/${businessId}/website/address/check?name=${encodeURIComponent(name)}`,
  );
}

export async function setAddress(businessId: string, subdomain: string) {
  return api<SiteView>(`/api/v1/businesses/${businessId}/website/address`, {
    method: "PUT",
    body: JSON.stringify({ subdomain }),
  });
}

export async function publishWebsite(businessId: string) {
  return api<{ status: string; publishedVersion: number; subdomain: string }>(
    `/api/v1/businesses/${businessId}/website/publish`,
    { method: "POST" },
  );
}

export async function unpublishWebsite(businessId: string) {
  return api<SiteView>(`/api/v1/businesses/${businessId}/website/unpublish`, { method: "POST" });
}

export async function getBusinessDetails(businessId: string) {
  return api<BusinessDetails>(`/api/v1/businesses/${businessId}`);
}

export async function saveBusinessDetails(businessId: string, details: Record<string, unknown>) {
  return api<BusinessDetails>(`/api/v1/businesses/${businessId}`, {
    method: "PUT",
    body: JSON.stringify(details),
  });
}

export async function uploadWebsiteImage(businessId: string, file: File) {
  const form = new FormData();
  form.append("file", file);
  const res = await fetch(`${API}/api/v1/businesses/${businessId}/assets`, {
    method: "POST",
    credentials: "include",
    headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
    body: form,
  });
  if (!res.ok) {
    let body: { message?: string } = {};
    try {
      body = await res.json();
    } catch {
      /* no body */
    }
    throw new ApiError(res.status, "ERROR", body.message || "We couldn't upload that picture.");
  }
  return (await res.json()) as { assetId: string };
}

/** Signed-in picture fetch (the browser cannot send the token from an img tag). */
export async function fetchAssetObjectUrl(businessId: string, assetId: string): Promise<string | null> {
  const res = await fetch(`${API}/api/v1/businesses/${businessId}/assets/${assetId}`, {
    credentials: "include",
    headers: accessToken ? { Authorization: `Bearer ${accessToken}` } : {},
  });
  if (!res.ok) return null;
  return URL.createObjectURL(await res.blob());
}

// ---- publishing: domains and visitor numbers ----

export type DomainRecord = { purpose: string; type: string; name: string; value: string };

export type DomainView = {
  id: string;
  domain: string;
  origin: "CONNECTED" | "PURCHASED";
  status: "AWAITING_PAYMENT" | "REGISTERING" | "PENDING_VERIFICATION" | "ACTIVE" | "FAILED";
  statusLabel: string;
  /** False for a domain owned without a website (for example, bought only for email). */
  hasWebsite?: boolean;
  message?: string | null;
  lastCheckedAt?: string | null;
  expiresAt?: string | null;
  registrantName?: string | null;
  registrantEmail?: string | null;
  priceCents?: number | null;
  records?: DomainRecord[];
  note?: string;
};

export type Analytics = {
  days: number;
  hasData: boolean;
  totalViews: number;
  daily: { day: string; views: number }[];
  topPages: { path: string; views: number }[];
};

export async function listDomains(businessId: string) {
  return api<{ testMode: boolean; items: DomainView[] }>(`/api/v1/businesses/${businessId}/domains`);
}

export async function searchDomain(businessId: string, name: string) {
  return api<{ domain: string; available: boolean; priceCents: number; currency: string; testMode: boolean }>(
    `/api/v1/businesses/${businessId}/domains/search?name=${encodeURIComponent(name)}`,
  );
}

/** AVAILABLE can be bought; TAKEN belongs to someone; NOT_SOLD is an extension we can't sell; UNKNOWN = no answer. */
export type DomainStatus = "AVAILABLE" | "TAKEN" | "NOT_SOLD" | "UNKNOWN";
export type DomainSuggestion = { domain: string; available: boolean; priceCents: number; status: DomainStatus };

/** Checks one name across the popular extensions ("mybusiness" gives mybusiness.co.za, .com, ...). */
export async function suggestDomains(businessId: string, name: string) {
  return api<{ name: string; exact: string; currency: string; testMode: boolean; results: DomainSuggestion[] }>(
    `/api/v1/businesses/${businessId}/domains/suggest?name=${encodeURIComponent(name)}`,
  );
}

export async function connectDomain(businessId: string, domain: string) {
  return api<DomainView>(`/api/v1/businesses/${businessId}/domains/connect`, {
    method: "POST",
    body: JSON.stringify({ domain }),
  });
}

export type BuyDomainInput = {
  domain: string;
  registrantName: string;
  registrantEmail: string;
  phone: string;
  address: string;
  city: string;
  province: string;
  postalCode: string;
  country: string;
  acceptTerms: boolean;
};

/** {@code checkoutUrl} is null for a bank transfer: show {@code bankDetails} instead. */
export type DomainCheckout = DomainView & {
  paymentId: string;
  checkoutUrl: string | null;
  amountCents: number;
  manual?: boolean;
  reference?: string;
  bankDetails?: BankDetails;
};

/** Reserves the domain and returns where to pay. The domain is registered only after payment. */
export async function buyDomain(businessId: string, input: BuyDomainInput) {
  return api<DomainCheckout>(`/api/v1/businesses/${businessId}/domains/buy`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function payForDomain(businessId: string, domainId: string) {
  return api<DomainCheckout>(`/api/v1/businesses/${businessId}/domains/${domainId}/pay`, { method: "POST" });
}

export async function pointDomainAtWebsite(businessId: string, domainId: string) {
  return api<DomainView>(`/api/v1/businesses/${businessId}/domains/${domainId}/use-for-website`, { method: "POST" });
}

export async function verifyDomain(businessId: string, domainId: string) {
  return api<DomainView>(`/api/v1/businesses/${businessId}/domains/${domainId}/verify`, { method: "POST" });
}

export async function removeDomain(businessId: string, domainId: string) {
  return api<{ removed: boolean }>(`/api/v1/businesses/${businessId}/domains/${domainId}`, { method: "DELETE" });
}

// ---- business email setup ----

export type EmailRecord = { purpose: string; type: string; name: string; value: string; priority: number | null };

export type EmailProvider = {
  code: string;
  name: string;
  price: string;
  description: string;
  orderUrl: string;
  steps: string[];
  records: EmailRecord[];
  note?: string;
};

export type EmailDomain = {
  id: string;
  domain: string;
  dnsManagedByUs: boolean;
  mx: { priority: number; host: string }[];
  detectedProvider: string;
  detectedLabel: string;
  hasEmail: boolean;
  spfFound: boolean;
  spfCount: number;
  summary: string;
};

export async function getEmailSetup(businessId: string) {
  return api<{ domains: EmailDomain[]; providers: EmailProvider[] }>(`/api/v1/businesses/${businessId}/email`);
}

export async function checkEmailSetup(businessId: string, domainId: string) {
  return api<EmailDomain>(`/api/v1/businesses/${businessId}/email/${domainId}/check`, { method: "POST" });
}

export async function getAnalytics(businessId: string, days = 30) {
  return api<Analytics>(`/api/v1/businesses/${businessId}/analytics?days=${days}`);
}

// ---- online shop ----

export type ShopFulfilment = {
  collection: boolean;
  collectionNote?: string | null;
  delivery: boolean;
  deliveryFeeCents: number;
  deliveryNote?: string | null;
  minOrderCents: number;
};

export type ShopBank =
  | { configured: false }
  | {
      configured: true;
      bankName: string;
      accountHolder: string;
      accountNumberMasked: string;
      branchCode: string;
      accountType: "CHEQUE" | "SAVINGS" | "TRANSMISSION" | "BUSINESS";
      updatedAt?: string | null;
    };

export type ShopOverview = {
  available: boolean;
  upgradeMessage: string;
  enabled: boolean;
  fulfilment: ShopFulfilment;
  payment: { eft: boolean; cash: boolean };
  bank: ShopBank;
  bankHistory: { at: string; bankName?: string | null; accountLast4?: string | null; removed: boolean }[];
  site?: { subdomain: string; published: boolean } | null;
  counts: { products: number; newOrders: number };
};

export type ShopSettingsInput = {
  enabled: boolean;
  collectionEnabled: boolean;
  collectionNote?: string;
  deliveryEnabled: boolean;
  deliveryFeeCents: number;
  deliveryNote?: string;
  minOrderCents: number;
  eftEnabled: boolean;
  cashEnabled: boolean;
};

export type BankInput = {
  bankName: string;
  accountHolder: string;
  accountNumber: string;
  branchCode: string;
  accountType: string;
  password: string;
};

export type Product = {
  id: string;
  name: string;
  description?: string | null;
  category?: string | null;
  priceCents: number;
  imageAssetIds: string[];
  inStock: boolean;
};

export type ProductInput = Omit<Product, "id">;

export type OrderStatus = "NEW" | "PAID" | "READY" | "COMPLETED" | "CANCELLED";

export type OrderItem = {
  productId?: string | null;
  name: string;
  unitPriceCents: number;
  quantity: number;
  lineTotalCents: number;
};

export type OrderSummary = {
  orderNumber: number;
  status: OrderStatus;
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
  items: OrderItem[];
};

export type OwnerOrder = OrderSummary & {
  id: string;
  customerPhone: string;
  customerEmail?: string | null;
  note?: string | null;
  paidAt?: string | null;
  updatedAt: string;
  nextStatuses: OrderStatus[];
};

export function formatRands(cents: number) {
  return "R" + (cents / 100).toLocaleString("en-ZA", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/** Whole rand amounts without cents ("R199"), other amounts with them ("R49,99"). */
export function formatRandsShort(cents: number) {
  return cents % 100 === 0 ? "R" + (cents / 100).toLocaleString("en-ZA") : formatRands(cents);
}

/** "49.99", "R 49,99" and "49" all become cents. Returns null when it isn't a price. */
export function parseRands(input: string): number | null {
  const cleaned = input.replace(/[R\s]/gi, "").replace(",", ".");
  if (!/^\d+(\.\d{1,2})?$/.test(cleaned)) return null;
  return Math.round(parseFloat(cleaned) * 100);
}

const shopBase = (businessId: string) => `/api/v1/businesses/${businessId}/shop`;

export async function getShop(businessId: string) {
  return api<ShopOverview>(shopBase(businessId));
}

export async function saveShopSettings(businessId: string, input: ShopSettingsInput) {
  return api<ShopOverview>(`${shopBase(businessId)}/settings`, { method: "PUT", body: JSON.stringify(input) });
}

export async function saveBankDetails(businessId: string, input: BankInput) {
  return api<ShopOverview>(`${shopBase(businessId)}/bank`, { method: "PUT", body: JSON.stringify(input) });
}

export async function removeBankDetails(businessId: string, password: string) {
  return api<ShopOverview>(`${shopBase(businessId)}/bank/remove`, {
    method: "POST",
    body: JSON.stringify({ password }),
  });
}

export async function listProducts(businessId: string) {
  return api<Product[]>(`${shopBase(businessId)}/products`);
}

export async function createProduct(businessId: string, input: ProductInput) {
  return api<Product>(`${shopBase(businessId)}/products`, { method: "POST", body: JSON.stringify(input) });
}

export async function updateProduct(businessId: string, productId: string, input: ProductInput) {
  return api<Product>(`${shopBase(businessId)}/products/${productId}`, { method: "PUT", body: JSON.stringify(input) });
}

export async function removeProduct(businessId: string, productId: string) {
  return api<{ removed: boolean }>(`${shopBase(businessId)}/products/${productId}`, { method: "DELETE" });
}

export async function listOrders(businessId: string, status?: OrderStatus) {
  return api<OwnerOrder[]>(`${shopBase(businessId)}/orders${status ? `?status=${status}` : ""}`);
}

export async function changeOrderStatus(businessId: string, orderId: string, status: OrderStatus) {
  return api<OwnerOrder>(`${shopBase(businessId)}/orders/${orderId}/status`, {
    method: "POST",
    body: JSON.stringify({ status }),
  });
}

// ---- plans, free trial and payment ----

export type PlanInfo = {
  code: string;
  name: string;
  description: string;
  highlights: string[];
  priceCents: number;
  available: boolean;
};

export type PlanCatalogue = { trialDays: number; testMode: boolean; manualPayments?: boolean; plans: PlanInfo[] };

export type BillingState = "NONE" | "TRIAL" | "ACTIVE" | "PAST_DUE" | "EXPIRED";

export type BillingStatus = {
  state: BillingState;
  trialDays: number;
  testMode: boolean;
  trialAvailable: boolean;
  plan?: { code: string; name: string };
  priceCents?: number;
  periodEndsAt?: string;
  daysLeft?: number;
  cancelAtPeriodEnd?: boolean;
  pausedOn?: string;
};

export async function getPlans() {
  return api<PlanCatalogue>("/api/v1/plans");
}

export async function getBilling(businessId: string) {
  return api<BillingStatus>(`/api/v1/businesses/${businessId}/billing`);
}

export async function startTrial(businessId: string, planCode: string) {
  return api<BillingStatus>(`/api/v1/businesses/${businessId}/billing/trial`, {
    method: "POST",
    body: JSON.stringify({ planCode }),
  });
}

/** Where to send the customer to pay, or (bank transfer) the details to pay into with their own reference. */
/** Where to send a bank transfer (EFT). {@code reference} is the customer's own, the same for every payment. */
export type BankDetails = {
  bankName: string;
  accountName: string;
  accountNumber: string;
  accountType?: string;
  branchCode?: string;
  reference: string;
};

export type Checkout = {
  paymentId: string;
  amountCents: number;
  redirectUrl: string | null;
  testMode: boolean;
  manual?: boolean;
  reference?: string;
  bankDetails?: BankDetails;
};
export async function subscribeToPlan(businessId: string, planCode: string) {
  return api<Checkout>(
    `/api/v1/businesses/${businessId}/billing/subscribe`,
    { method: "POST", body: JSON.stringify({ planCode }) },
  );
}

export async function cancelPlan(businessId: string) {
  return api<BillingStatus>(`/api/v1/businesses/${businessId}/billing/cancel`, { method: "POST" });
}

export async function keepPlan(businessId: string) {
  return api<BillingStatus>(`/api/v1/businesses/${businessId}/billing/keep`, { method: "POST" });
}

export async function getTestPayment(paymentId: string) {
  return api<{ amountCents: number; description: string; status: string; purpose?: string }>(`/api/v1/public/payments/test/${paymentId}`);
}

export async function settleTestPayment(paymentId: string, paid: boolean) {
  return api<{ amountCents: number; description: string; status: string; purpose?: string }>(`/api/v1/public/payments/test/${paymentId}`, {
    method: "POST",
    body: JSON.stringify({ paid }),
  });
}

// ---- AI logo suggestions ----

export type LogoSuggestion = {
  source: "AI" | "TEMPLATE";
  svg: string;
  templateCode?: string | null;
  paletteId?: string | null;
  fontId?: string | null;
};

export type LogoSuggestions = { suggestions: LogoSuggestion[]; aiUsed: boolean; aiRemainingToday: number };

/** AI-drafted logos first; templates fill in when AI is off, busy or over today's limit. */
export async function suggestLogos(
  businessId: string,
  input: { idea?: string; count?: number; paletteId?: string | null; fontId?: string | null },
) {
  return api<LogoSuggestions>(`/api/v1/businesses/${businessId}/brand/logo-suggestions`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

/** Saves an AI suggestion as the business's logo. The server checks the SVG again. */
export async function saveAiLogo(businessId: string, svg: string) {
  return api<Brand>(`/api/v1/businesses/${businessId}/brand/logo-suggestions/save`, {
    method: "POST",
    body: JSON.stringify({ svg }),
  });
}

// ---- choosing a website look ----

export type DesignTierName = "ESSENTIAL" | "PLUS" | "PREMIUM";

export type TemplatePreview = TemplateInfo & {
  site: SiteView;
  tier: DesignTierName;
  /** Cheapest plan that includes this look, for example "Business". */
  requiredPlan: string;
  /** True when the account's plan doesn't include this look. */
  locked: boolean;
  /** True for the look this website uses now. */
  current: boolean;
};

/** Switches the website to another look. Words, pictures and section choices are carried over. */
export async function changeWebsiteLook(businessId: string, templateCode: string) {
  return api<SiteView>(`/api/v1/businesses/${businessId}/website/template`, {
    method: "POST",
    body: JSON.stringify({ templateCode }),
  });
}

/** Every design filled in with this business's own name, details and brand. Nothing is saved. */
export async function listTemplatePreviews(businessId: string) {
  return api<TemplatePreview[]>(`/api/v1/businesses/${businessId}/website/previews`);
}

// ---- enquiries (messages from the contact form on a customer's website) ----
export type Enquiry = {
  id: string;
  name: string;
  contact: string;
  message: string;
  status: "NEW" | "READ" | "REPLIED";
  createdAt: string;
};

export async function getEnquiries(businessId: string, status?: string) {
  const q = status ? `?status=${encodeURIComponent(status)}` : "";
  return api<{ items: Enquiry[]; newCount: number }>(`/api/v1/businesses/${businessId}/enquiries${q}`);
}

export async function setEnquiryStatus(businessId: string, enquiryId: string, status: Enquiry["status"]) {
  return api<Enquiry>(`/api/v1/businesses/${businessId}/enquiries/${enquiryId}/status`, {
    method: "POST",
    body: JSON.stringify({ status }),
  });
}

// ---- staff (admin portal) ----
export type StaffRole = "ADMIN" | "SUPPORT" | "FINANCE";

export type AdminCustomer = {
  userId: string;
  email: string;
  fullName: string;
  phone: string | null;
  userStatus: string;
  joinedAt: string;
  businessId: string | null;
  businessName: string | null;
  subdomain: string | null;
  websiteStatus: string | null;
  suspended: boolean;
  suspendedReason: string | null;
  planStatus: string | null;
};

export type AdminPayment = {
  id: string;
  createdAt: string;
  paidAt: string | null;
  businessId: string;
  businessName: string;
  purpose: string;
  amountCents: number;
  currency: string;
  method: string;
  provider: string;
  /** The customer's permanent bank transfer reference (EFT), or the provider's reference. */
  reference: string | null;
  customerEmail: string | null;
  status: string;
  description: string | null;
  failureReason: string | null;
};

export type AdminFlag = { key: string; enabled: boolean; description: string };

export type AdminAuditRow = {
  seq: number;
  actorEmail: string | null;
  actorRole: string | null;
  action: string;
  targetType: string | null;
  targetId: string | null;
  detail: string | null;
  createdAt: string;
};

export const adminMe = () => api<{ role: StaffRole }>("/api/v1/admin/me");
export const adminCustomers = (q: string) =>
  api<AdminCustomer[]>(`/api/v1/admin/customers?q=${encodeURIComponent(q)}`);
export const adminSuspend = (businessId: string, reason: string) =>
  api(`/api/v1/admin/businesses/${businessId}/suspend`, { method: "POST", body: JSON.stringify({ reason }) });
export const adminReinstate = (businessId: string) =>
  api(`/api/v1/admin/businesses/${businessId}/reinstate`, { method: "POST" });
export const adminPayments = (status: string, reference = "") => {
  const q = new URLSearchParams();
  if (status) q.set("status", status);
  if (reference.trim()) q.set("reference", reference.trim());
  const qs = q.toString();
  return api<AdminPayment[]>(`/api/v1/admin/payments${qs ? `?${qs}` : ""}`);
};
export const adminConfirmPayment = (paymentId: string) =>
  api(`/api/v1/admin/payments/${paymentId}/confirm`, { method: "POST" });
export const adminFlags = () => api<AdminFlag[]>("/api/v1/admin/flags");
export const adminSetFlag = (key: string, enabled: boolean) =>
  api(`/api/v1/admin/flags/${encodeURIComponent(key)}`, { method: "POST", body: JSON.stringify({ enabled }) });
export const adminAudit = (limit = 50) => api<AdminAuditRow[]>(`/api/v1/admin/audit?limit=${limit}`);
export const adminVerifyAudit = () =>
  api<{ intact: boolean; rowsChecked: number; firstBrokenSeq: number | null }>("/api/v1/admin/audit/verify");

// ---- AI website writer ----
export type AiDraftStatus = { enabled: boolean; monthlyLimit: number; usedThisMonth: number };
export type AiDraftProposal = { sectionId: string; type: string; content: Record<string, unknown> };
export type AiDraft = { sections: AiDraftProposal[]; remainingThisMonth: number };

export async function getAiDraftStatus(businessId: string) {
  return api<AiDraftStatus>(`/api/v1/businesses/${businessId}/website/ai-draft`);
}

/** Proposes words for the website. Nothing is saved: the owner chooses what to keep. */
export async function requestAiDraft(
  businessId: string,
  input: { prompt?: string; tone?: string; services?: string[]; audience?: string; different?: string },
) {
  return api<AiDraft>(`/api/v1/businesses/${businessId}/website/ai-draft`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

// ---- support ----

export type SupportStatus = "OPEN" | "IN_PROGRESS" | "RESOLVED";
export type SupportMessage = { id: string; fromStaff: boolean; ai?: boolean; body: string; createdAt: string };
export type SupportRequest = {
  id: string;
  subject: string;
  status: SupportStatus;
  createdAt: string;
  updatedAt: string;
  /** True when the team sent the latest message (the customer has something to read). */
  lastFromStaff?: boolean;
  /** Customer view: Brightway replied and the customer has not opened it since. */
  unread?: boolean;
  businessName?: string;
  customerEmail?: string;
  messages?: SupportMessage[];
};
export type FaqItem = { question: string; answer: string };

export const getFaq = () => api<FaqItem[]>("/api/v1/public/faq");
export const mySupportRequests = () => api<{ items: SupportRequest[] }>("/api/v1/support/requests");
export const getSupportRequest = (id: string) => api<SupportRequest>(`/api/v1/support/requests/${id}`);
export const openSupportRequest = (businessId: string, subject: string, message: string) =>
  api<SupportRequest>("/api/v1/support/requests", {
    method: "POST",
    body: JSON.stringify({ businessId, subject, message }),
  });
export const replyToSupportRequest = (id: string, message: string) =>
  api<SupportRequest>(`/api/v1/support/requests/${id}/reply`, { method: "POST", body: JSON.stringify({ message }) });

export const adminSupportQueue = (status: string) =>
  api<{ items: SupportRequest[]; openCount: number }>(
    `/api/v1/admin/support${status ? `?status=${encodeURIComponent(status)}` : ""}`,
  );
export const adminSupportRequest = (id: string) => api<SupportRequest>(`/api/v1/admin/support/${id}`);
export const adminSupportReply = (id: string, message: string) =>
  api<SupportRequest>(`/api/v1/admin/support/${id}/reply`, { method: "POST", body: JSON.stringify({ message }) });
export const adminSupportStatus = (id: string, status: SupportStatus) =>
  api<SupportRequest>(`/api/v1/admin/support/${id}/status`, { method: "POST", body: JSON.stringify({ status }) });

// ---- staff overview ----
export type AdminOverview = {
  generatedAt: string;
  customers: {
    total: number;
    verified: number;
    unverified: number;
    last7Days: number;
    last30Days: number;
    previous30Days: number;
    businesses: number;
    onNoPlan: number;
    signupsPerDay: { day: string; signups: number }[];
  };
  /** Finance and admins only. */
  plans?: { code: string; name: string; paying: number; trial: number; pastDue: number; mrrCents: number }[];
  revenue?: {
    mrrCents: number;
    payingCustomers: number;
    onTrial: number;
    pastDue: number;
    cancellingAtPeriodEnd: number;
    expiredLast30Days: number;
    collectedLast30DaysCents: number;
    paymentsAwaitingConfirmation: number;
  };
  /** Support and admins only. */
  websites?: { total: number; published: number; drafts: number; suspended: number; createdLast7Days: number };
  tickets?: {
    open: number;
    inProgress: number;
    resolvedLast7Days: number;
    oldestOpenSince: string | null;
    waitingForUs: number;
    recent: {
      id: string;
      subject: string;
      status: string;
      businessName: string;
      waitingForUs: boolean;
      createdAt: string;
      updatedAt: string;
    }[];
  };
  /** Admins only. */
  usage?: { aiDraftsThisMonth: number; enquiriesLast7Days: number };
};

export const adminOverview = () => api<AdminOverview>("/api/v1/admin/overview");
