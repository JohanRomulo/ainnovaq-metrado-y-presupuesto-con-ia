"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { usePathname, useRouter } from "next/navigation";
import { createContext, useCallback, useContext, useEffect, useMemo } from "react";

import { api, ApiError, setSessionExpiredHandler, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";

export type Role = "ADMINISTRATOR" | "ARCHITECT";

export type SessionUser = { id: number; name: string; email: string; role: Role };

type Session = { user: SessionUser; isAdmin: boolean; logout: () => Promise<void> };

const SessionContext = createContext<Session | null>(null);

export const ME_QUERY = ["auth", "me"] as const;

function toUser(u: components["schemas"]["UserResponse"]): SessionUser {
  return { id: u.id ?? 0, name: u.name ?? "", email: u.email ?? "", role: u.role ?? "ARCHITECT" };
}

function currentPage(pathname: string) {
  return pathname + window.location.search;
}

export function loginUrl(next: string, expired: boolean) {
  const params = new URLSearchParams();
  if (next && next !== "/") params.set("next", next);
  if (expired) params.set("expirada", "1");
  const query = params.toString();
  return query ? `/login?${query}` : "/login";
}

export function SessionProvider({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const pathname = usePathname();
  const queryClient = useQueryClient();
  const me = useQuery({
    queryKey: ME_QUERY,
    queryFn: async () => toUser(await unwrap(api.GET("/api/auth/me"))),
    staleTime: 5 * 60_000,
    retry: (failures, error) => !(error instanceof ApiError && error.status < 500) && failures < 20,
    retryDelay: 3000,
  });

  useEffect(() => {
    setSessionExpiredHandler(() => {
      queryClient.clear();
      router.replace(loginUrl(currentPage(pathname), true));
    });
  }, [queryClient, router, pathname]);

  const unauthenticated = me.error instanceof ApiError && me.error.status === 401;
  useEffect(() => {
    if (unauthenticated) router.replace(loginUrl(currentPage(pathname), false));
  }, [unauthenticated, router, pathname]);

  const logout = useCallback(async () => {
    await api.POST("/api/auth/logout");
    queryClient.clear();
    router.replace("/login");
  }, [queryClient, router]);

  const session = useMemo<Session | null>(
    () => (me.data ? { user: me.data, isAdmin: me.data.role === "ADMINISTRATOR", logout } : null),
    [me.data, logout],
  );

  if (me.error && !unauthenticated && !me.data) {
    throw me.error;
  }
  if (!session) {
    return <div className="grid min-h-screen place-items-center text-muted-foreground">Cargando…</div>;
  }
  return <SessionContext.Provider value={session}>{children}</SessionContext.Provider>;
}

export function useSession(): Session {
  const session = useContext(SessionContext);
  if (!session) throw new Error("useSession outside SessionProvider");
  return session;
}
