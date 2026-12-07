export const API_BASE_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

const ACCESS_TOKEN_KEY = "libmanager_access_token";
const REFRESH_TOKEN_KEY = "libmanager_refresh_token";
const BRANCH_ID_KEY = "libmanager_active_branch_id";
const STUDENT_ACCESS_TOKEN_KEY = "libmanager_student_access_token";

export class ApiError extends Error {
  status: number;
  title: string;
  detail: string;
  reasonCode?: string;
  errors?: Record<string, string>;

  constructor(payload: {
    status: number;
    title?: string;
    detail?: string;
    reasonCode?: string;
    errors?: Record<string, string>;
  }) {
    super(payload.detail ?? payload.title ?? `Request failed (${payload.status})`);
    this.status = payload.status;
    this.title = payload.title ?? "Error";
    this.detail = payload.detail ?? this.message;
    this.reasonCode = payload.reasonCode;
    this.errors = payload.errors;
  }
}

export function getStoredAccessToken(): string | null {
  if (typeof window === "undefined") return null;
  return window.localStorage.getItem(ACCESS_TOKEN_KEY);
}

export function getStoredBranchId(): string | null {
  if (typeof window === "undefined") return null;
  return window.localStorage.getItem(BRANCH_ID_KEY);
}

export function setStoredBranchId(branchId: string | null): void {
  if (typeof window === "undefined") return;
  if (branchId) {
    window.localStorage.setItem(BRANCH_ID_KEY, branchId);
  } else {
    window.localStorage.removeItem(BRANCH_ID_KEY);
  }
}

export function storeAuthSession(tokens: {
  accessToken: string;
  refreshToken: string;
  branchId?: string | null;
}): void {
  if (typeof window === "undefined") return;
  window.localStorage.setItem(ACCESS_TOKEN_KEY, tokens.accessToken);
  window.localStorage.setItem(REFRESH_TOKEN_KEY, tokens.refreshToken);
  if (tokens.branchId) {
    window.localStorage.setItem(BRANCH_ID_KEY, tokens.branchId);
  }
}

export function clearAuthSession(): void {
  if (typeof window === "undefined") return;
  window.localStorage.removeItem(ACCESS_TOKEN_KEY);
  window.localStorage.removeItem(REFRESH_TOKEN_KEY);
  window.localStorage.removeItem(BRANCH_ID_KEY);
}

export function getStudentAccessToken(): string | null {
  if (typeof window === "undefined") return null;
  return window.localStorage.getItem(STUDENT_ACCESS_TOKEN_KEY);
}

export function setStudentAccessToken(token: string | null): void {
  if (typeof window === "undefined") return;
  if (token) {
    window.localStorage.setItem(STUDENT_ACCESS_TOKEN_KEY, token);
  } else {
    window.localStorage.removeItem(STUDENT_ACCESS_TOKEN_KEY);
  }
}

let inFlightRefresh: Promise<boolean> | null = null;

async function tryRefreshSession(): Promise<boolean> {
  if (typeof window === "undefined") return false;
  if (inFlightRefresh) return inFlightRefresh;

  inFlightRefresh = (async () => {
    try {
      const refreshToken = window.localStorage.getItem(REFRESH_TOKEN_KEY);
      const res = await fetch(`${API_BASE_URL}/api/v1/auth/refresh`, {
        method: "POST",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(refreshToken ? { refreshToken } : {}),
      });
      if (!res.ok) {
        clearAuthSession();
        return false;
      }
      const data = (await res.json()) as {
        accessToken: string;
        refreshToken: string;
        branchId?: string | null;
      };
      storeAuthSession(data);
      return true;
    } catch {
      return false;
    } finally {
      inFlightRefresh = null;
    }
  })();

  return inFlightRefresh;
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit & { studentAuth?: boolean; skipAuthRefresh?: boolean } = {}
): Promise<T> {
  const { studentAuth = false, skipAuthRefresh = false, headers: customHeaders, ...rest } = options;

  const buildHeaders = (): Headers => {
    const h = new Headers(customHeaders);
    if (!h.has("Content-Type") && !(rest.body instanceof FormData)) {
      h.set("Content-Type", "application/json");
    }
    if (studentAuth) {
      const sToken = getStudentAccessToken();
      if (sToken && !h.has("Authorization")) {
        h.set("Authorization", `Bearer ${sToken}`);
      }
    } else {
      const token = getStoredAccessToken();
      if (token && !h.has("Authorization")) {
        h.set("Authorization", `Bearer ${token}`);
      }
      const branchId = getStoredBranchId();
      if (branchId && !h.has("X-Branch-Id")) {
        h.set("X-Branch-Id", branchId);
      }
    }
    return h;
  };

  let res = await fetch(`${API_BASE_URL}${path}`, {
    ...rest,
    credentials: "include",
    headers: buildHeaders(),
  });

  if (res.status === 401 && !studentAuth && !skipAuthRefresh) {
    const refreshed = await tryRefreshSession();
    if (refreshed) {
      res = await fetch(`${API_BASE_URL}${path}`, {
        ...rest,
        credentials: "include",
        headers: buildHeaders(),
      });
    } else if (typeof window !== "undefined" && window.location.pathname.startsWith("/dashboard")) {
      window.location.assign("/login");
    }
  }

  if (!res.ok) {
    let payload: Record<string, unknown> = {};
    try {
      payload = (await res.json()) as Record<string, unknown>;
    } catch {
      payload = {};
    }
    throw new ApiError({
      status: res.status,
      title: typeof payload.title === "string" ? payload.title : res.statusText,
      detail: typeof payload.detail === "string" ? payload.detail : undefined,
      reasonCode: typeof payload.reasonCode === "string" ? payload.reasonCode : undefined,
      errors:
        payload.errors && typeof payload.errors === "object"
          ? (payload.errors as Record<string, string>)
          : undefined,
    });
  }

  if (res.status === 204) {
    return undefined as T;
  }
  const contentType = res.headers.get("content-type") ?? "";
  if (contentType.includes("application/json") || contentType.includes("application/problem+json")) {
    return (await res.json()) as T;
  }
  return (await res.text()) as unknown as T;
}

export async function downloadWithAuth(path: string, filename: string): Promise<void> {
  const buildDownloadHeaders = () => {
    const headers = new Headers();
    const token = getStoredAccessToken();
    const branchId = getStoredBranchId();
    if (token) headers.set("Authorization", `Bearer ${token}`);
    if (branchId) headers.set("X-Branch-Id", branchId);
    return headers;
  };

  let res = await fetch(`${API_BASE_URL}${path}`, {
    credentials: "include",
    headers: buildDownloadHeaders(),
  });
  if (res.status === 401 && (await tryRefreshSession())) {
    res = await fetch(`${API_BASE_URL}${path}`, {
      credentials: "include",
      headers: buildDownloadHeaders(),
    });
  }
  if (!res.ok) {
    throw new ApiError({ status: res.status, detail: "Download failed" });
  }
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}
