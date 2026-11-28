import { useQuery } from "@tanstack/react-query";

import { api, ApiError, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";

type Schemas = components["schemas"];
export type Inspection = Schemas["DrawingInspection"];
export type DrawingSheets = Schemas["DrawingSheets"];
export type SheetDetails = Schemas["SheetDetails"];
export type ViewDetails = Schemas["ViewDetails"];
export type ViewRole = NonNullable<ViewDetails["role"]>;
export type Discipline = NonNullable<SheetDetails["discipline"]>;

export function useProjectVersions(projectId: number) {
  return useQuery({
    queryKey: ["upload-project", projectId],
    queryFn: async () => {
      const path = { params: { path: { id: projectId } } };
      const [project, sets] = await Promise.all([
        unwrap(api.GET("/api/projects/{id}", path)),
        unwrap(api.GET("/api/projects/{projectId}/drawing-sets", { params: { path: { projectId } } })),
      ]);
      return { name: project.name ?? "", sets };
    },
  });
}

export const setKey = (setId: number) => ["upload-set", setId] as const;

export function useDrawingSet(setId: number | null) {
  return useQuery({
    queryKey: setKey(setId ?? 0),
    enabled: setId != null,
    queryFn: () => unwrap(api.GET("/api/drawing-sets/{id}", { params: { path: { id: setId! } } })),
  });
}

export function useInspection(setId: number | null) {
  return useQuery({
    queryKey: ["upload-inspection", setId],
    enabled: setId != null,
    staleTime: Infinity,
    gcTime: Infinity,
    retry: (_, error) => error instanceof ApiError && (error.code === "INSPECTION_IN_PROGRESS" || error.status === 504),
    retryDelay: 5000,
    queryFn: () => unwrap(api.POST("/api/drawing-sets/{id}/inspect", { params: { path: { id: setId! } } })),
  });
}

export const sheetsKey = (setId: number) => ["upload-sheets", setId] as const;

export function useSheets(setId: number | null) {
  return useQuery({
    queryKey: sheetsKey(setId ?? 0),
    enabled: setId != null,
    queryFn: () => unwrap(api.GET("/api/drawing-sets/{id}/sheets", { params: { path: { id: setId! } } })),
  });
}

export type FloorRead = Schemas["FloorRead"];

export function useFloorsRead(setId: number | null) {
  return useQuery({
    queryKey: [...sheetsKey(setId ?? 0), "floors-read"],
    enabled: setId != null,
    queryFn: () => unwrap(api.GET("/api/drawing-sets/{id}/floors-read", { params: { path: { id: setId! } } })),
  });
}

export function floorsOfSection(read: FloorRead[] | undefined, sheetCode: string | null | undefined, title: string | null | undefined): FloorRead[] {
  return (read ?? []).filter((f) => (f.sheetCode ?? null) === (sheetCode ?? null) && (f.viewTitle ?? null) === (title ?? null));
}

export const statusKey = (setId: number) => ["upload-status", setId] as const;

export function useProcessing(setId: number, running: boolean, enabled = true) {
  return useQuery({
    queryKey: statusKey(setId),
    enabled,
    refetchInterval: running ? 1000 : false,
    queryFn: async () => {
      const { data, response } = await api.GET("/api/drawing-sets/{id}/process/status", { params: { path: { id: setId } } });
      if (response.status === 404) return null;
      if (!response.ok || !data) throw new Error("No se pudo leer el avance del procesado");
      return data;
    },
  });
}

export const resultKey = (setId: number) => ["upload-result", setId] as const;

export function useResult(setId: number, enabled: boolean) {
  return useQuery({
    queryKey: resultKey(setId),
    enabled,
    queryFn: async () => {
      const path = { params: { path: { id: setId } } };
      const [elements, heights] = await Promise.all([
        unwrap(api.GET("/api/drawing-sets/{id}/elements", path)),
        unwrap(api.GET("/api/drawing-sets/{id}/height-suggestions", path)),
      ]);
      return {
        elements: elements.length,
        review: elements.filter((e) => e.reviewStatus !== "OK" && !e.reviewed).length,
        setAside: elements.filter((e) => e.elementClass === "OTHER").length,
        heights: heights.length,
      };
    },
  });
}
