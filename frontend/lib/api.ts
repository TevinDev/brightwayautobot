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

export function errorMessage(err: unknown): string {
  if (err instanceof Error) return err.message;
  return "Something went wrong. Please try again.";
}
