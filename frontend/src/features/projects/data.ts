import { useQuery } from "@tanstack/react-query";

import { api, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { money } from "@/lib/format";

import type { ProjectStatus, ShownStatus } from "./labels";

export { PROJECT_TYPES, type ProjectStatus, type ProjectType, type ShownStatus, STATUSES } from "./labels";

type Schemas = components["schemas"];
export type Project = Schemas["ProjectResponse"];
export type ProjectSummary = Schemas["ProjectSummary"];
export type Movement = Schemas["Movement"];
export function shownStatus(p: Project, s: ProjectSummary | undefined): ShownStatus {
  return p.status === "IN_TAKEOFF" && s && !s.versions ? "WITHOUT_DRAWINGS" : (p.status ?? "IN_TAKEOFF");
}

export const projectKey = (id: number) => ["project", id] as const;

export function useDashboard() {
  return useQuery({ queryKey: ["dashboard"], queryFn: () => unwrap(api.GET("/api/dashboard")) });
}

export function useSummaries() {
  return useQuery({
    queryKey: ["project-summaries"],
    queryFn: async () => new Map((await unwrap(api.GET("/api/dashboard/projects"))).map((s) => [s.projectId!, s])),
  });
}

export function useProjects(filters: { q: string; status: ProjectStatus | ""; clientId: number | null; page: number }) {
  return useQuery({
    queryKey: ["projects", filters],
    placeholderData: (previous) => previous,
    queryFn: () =>
      unwrap(
        api.GET("/api/projects", {
          params: {
            query: {
              q: filters.q.trim() || undefined,
              status: filters.status || undefined,
              clientId: filters.clientId ?? undefined,
              page: filters.page,
              size: 20,
            },
          },
        }),
      ),
  });
}

export function useClients() {
  return useQuery({
    queryKey: ["clients-all"],
    staleTime: 60_000,
    queryFn: async () => (await unwrap(api.GET("/api/clients", { params: { query: { size: 200 } } }))).content ?? [],
  });
}

export function useActiveUsers(enabled: boolean) {
  return useQuery({
    queryKey: ["users-active"],
    enabled,
    staleTime: 60_000,
    queryFn: async () => (await unwrap(api.GET("/api/users"))).filter((u) => u.active),
  });
}

export function useProject(id: number) {
  return useQuery({ queryKey: projectKey(id), queryFn: () => unwrap(api.GET("/api/projects/{id}", { params: { path: { id } } })) });
}

export function useHistory(id: number) {
  return useQuery({
    queryKey: ["project-history", id],
    queryFn: () => unwrap(api.GET("/api/projects/{id}/history", { params: { path: { id } } })),
  });
}

export function useMovements(id: number) {
  return useQuery({
    queryKey: ["project-movements", id],
    queryFn: () => unwrap(api.GET("/api/dashboard/projects/{id}/movements", { params: { path: { id } } })),
  });
}

export function movementText(m: Movement): { title: string; detail: string } {
  const project = m.projectName ?? "";
  switch (m.type) {
    case "PROJECT_CREATED":
      return { title: "Proyecto creado", detail: project };
    case "DRAWING_SET_UPLOADED":
      return { title: `Planos v${m.version} subidos`, detail: `${project} · ${m.count ?? 0} ${m.count === 1 ? "archivo" : "archivos"}` };
    case "TAKEOFF_APPROVED":
      return { title: "Metrado aprobado", detail: project };
    case "BUDGET_GENERATED":
      return { title: "Presupuesto generado", detail: `${project} · ${money(m.amount)}` };
    case "CATALOG_IMPORTED":
      return { title: "Suplemento de costos importado", detail: `${m.source ?? ""} · ${m.count ?? 0} partidas` };
    default:
      return { title: m.type ?? "", detail: project };
  }
}

const time = new Intl.DateTimeFormat("es-PE", { hour: "2-digit", minute: "2-digit" });
const day = new Intl.DateTimeFormat("es-PE", { day: "numeric", month: "short" });
const date = new Intl.DateTimeFormat("es-PE", { day: "numeric", month: "short", year: "numeric" });

export function when(iso: string | undefined): string {
  if (!iso) return "";
  const d = new Date(iso);
  const today = new Date();
  const days = Math.round((new Date(today.toDateString()).getTime() - new Date(d.toDateString()).getTime()) / 86_400_000);
  if (days === 0) return `hoy ${time.format(d)}`;
  if (days === 1) return `ayer ${time.format(d)}`;
  return d.getFullYear() === today.getFullYear() ? day.format(d) : date.format(d);
}

export const longDate = (iso: string | undefined) => (iso ? date.format(new Date(iso)) : "");

export function deletionWarning(versions: number) {
  if (!versions) return "No tiene planos, así que no se pierde ningún metrado ni presupuesto.";
  return `Tiene ${versions === 1 ? "1 versión" : `${versions} versiones`} de planos: se borrarán con sus metrados y presupuestos, y no se puede deshacer.`;
}
