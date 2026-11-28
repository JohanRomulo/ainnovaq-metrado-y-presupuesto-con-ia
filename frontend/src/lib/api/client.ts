import createClient from "openapi-fetch";

import { errorMessage } from "@/lib/messages";

import type { paths } from "./schema";

const CSRF_COOKIE = "XSRF-TOKEN";
const CSRF_HEADER = "X-XSRF-TOKEN";
const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
    readonly details: Record<string, unknown> = {},
  ) {
    super(errorMessage(code));
  }
}

function readCookie(name: string): string | undefined {
  return document.cookie
    .split("; ")
    .find((c) => c.startsWith(`${name}=`))
    ?.slice(name.length + 1);
}

export async function csrfToken(): Promise<string | undefined> {
  if (!readCookie(CSRF_COOKIE)) {
    await fetch("/api/auth/csrf", { credentials: "same-origin" });
  }
  const token = readCookie(CSRF_COOKIE);
  return token ? decodeURIComponent(token) : undefined;
}

type Renewal = "renewed" | "rejected" | "unavailable";

let refreshing: Promise<Renewal> | null = null;

function refreshSession(): Promise<Renewal> {
  refreshing ??= (async () => {
    try {
      const token = await csrfToken();
      const response = await fetch("/api/auth/refresh", {
        method: "POST",
        credentials: "same-origin",
        headers: token ? { [CSRF_HEADER]: token } : {},
      });
      if (response.ok) return "renewed";
      return response.status === 401 ? "rejected" : "unavailable";
    } catch {
      return "unavailable";
    } finally {
      refreshing = null;
    }
  })();
  return refreshing;
}

const SESSION_CALLS = new Set(["/api/auth/login", "/api/auth/refresh", "/api/auth/logout", "/api/auth/csrf"]);

let onSessionExpired: () => void = () => {};

export function setSessionExpiredHandler(handler: () => void) {
  onSessionExpired = handler;
}

async function sessionFetch(request: Request): Promise<Response> {
  if (!SAFE_METHODS.has(request.method)) {
    const token = await csrfToken();
    if (token) {
      request.headers.set(CSRF_HEADER, token);
    }
  }
  const retry = request.clone();
  const response = await fetch(request);
  if (response.status !== 401 || SESSION_CALLS.has(new URL(request.url).pathname)) {
    return response;
  }
  const renewal = await refreshSession();
  if (renewal === "renewed") {
    return fetch(retry);
  }
  if (renewal === "rejected") {
    onSessionExpired();
    return response;
  }
  return new Response(JSON.stringify({ code: "NETWORK" }), { status: 503, headers: { "Content-Type": "application/json" } });
}

export const api = createClient<paths>({ baseUrl: "", credentials: "same-origin", fetch: sessionFetch });

export async function unwrap<T>(
  result: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<T> {
  const { data, error, response } = await result;
  if (response.ok) {
    return data as T;
  }
  const problem = (error ?? {}) as { code?: string } & Record<string, unknown>;
  const code = problem.code ?? (response.status === 403 ? "FORBIDDEN" : undefined);
  throw new ApiError(response.status, code, problem);
}
