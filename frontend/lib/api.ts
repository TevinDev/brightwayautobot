"use client";

const API = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";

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
    credentials: "include",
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
}) {
  return api<{ message: string }>("/api/v1/auth/register", {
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

export async function login(email: string, password: string) {
  const result = await api<{ accessToken: string }>("/api/v1/auth/login", {
    method: "POST",
    body: JSON.stringify({ email, password }),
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
    onboarding: { currentStep: string; completed: boolean };
    businesses: { id: string; name: string; category: string }[];
  }>("/api/v1/me");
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

export function logoUrl(businessId: string, format: "svg" | "png" = "svg") {
  return `${API}/api/v1/businesses/${businessId}/brand/logo?format=${format}`;
}

export function errorMessage(err: unknown): string {
  if (err instanceof Error) return err.message;
  return "Something went wrong. Please try again.";
}
