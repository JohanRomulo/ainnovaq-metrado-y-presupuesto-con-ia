"use client";

import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { toast } from "sonner";

import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { api, ApiError, unwrap } from "@/lib/api/client";
import { errorMessage } from "@/lib/messages";

import { box, type Point, rectangleFrom } from "../takeoff/geometry";
import type { InstallationSystem } from "./components/view-fields";
import { type Discipline, type SheetDetails, sheetsKey, type ViewDetails, type ViewRole } from "./data";

export type SheetPatch = { code?: string; name?: string; discipline?: Discipline };
export type ViewPatch = { title?: string; role?: ViewRole; discipline?: Discipline | null; floorLevel?: string; floorLevelTo?: string; system?: InstallationSystem | null; scale?: string };

export type Selected = { kind: "sheet" | "view"; id: number } | null;

const fail = (e: unknown) => toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));

export const frameOf = (a: Point, b: Point): number[][] => {
  const [x0, y0, x1, y1] = box([a, b]);
  return rectangleFrom([x0, y0], [x1, y1]);
};

export const outlineOf = (outline: number[][] | undefined): Point[] => (outline ?? []).map(([x, y]) => [x, y] as Point);

export const elementsIn = (item: SheetDetails | ViewDetails): number =>
  "role" in item ? ((item as ViewDetails).elementCount ?? 0) : ((item as SheetDetails).views ?? []).reduce((n, v) => n + (v.elementCount ?? 0), 0);

export function useSheetActions(setId: number) {
  const queryClient = useQueryClient();
  const refresh = () => queryClient.invalidateQueries({ queryKey: sheetsKey(setId) });
  const run = async <T,>(call: () => Promise<T>): Promise<T | null> => {
    try {
      const result = await call();
      await refresh();
      return result;
    } catch (e) {
      fail(e);
      await refresh();
      return null;
    }
  };

  return {
    refresh,
    saveSheet: (sheet: SheetDetails, patch: SheetPatch) => {
      const body = { code: sheet.code ?? "", name: sheet.name ?? "", discipline: sheet.discipline, confirmed: false, ...patch };
      if (body.code === (sheet.code ?? "") && body.name === (sheet.name ?? "") && body.discipline === sheet.discipline) return Promise.resolve(null);
      return run(() => unwrap(api.PUT("/api/sheets/{id}", { params: { path: { id: sheet.id! } }, body })));
    },
    saveView: (view: ViewDetails, patch: ViewPatch) => {
      const body = {
        title: view.title ?? "",
        role: view.role ?? "OTHER",
        discipline: view.discipline ?? null,
        floorLevel: view.floorLevel ?? "",
        floorLevelTo: view.floorLevelTo ?? "",
        system: view.system ?? null,
        scale: view.scale ?? undefined,
        confirmed: false,
        ...patch,
      };
      if (body.scale === "") body.scale = undefined;
      const same =
        body.title === (view.title ?? "") &&
        body.role === view.role &&
        body.discipline === (view.discipline ?? null) &&
        body.floorLevel === (view.floorLevel ?? "") &&
        body.floorLevelTo === (view.floorLevelTo ?? "") &&
        body.system === (view.system ?? null) &&
        body.scale === (view.scale ?? undefined);
      if (same) return Promise.resolve(null);
      return run(() =>
        unwrap(api.PUT("/api/drawing-views/{id}", { params: { path: { id: view.id! } }, body: { ...body, discipline: body.discipline ?? undefined, system: body.system ?? undefined } })),
      );
    },
    addSheet: (drawingId: number, outline: number[][]) =>
      run(() => unwrap(api.POST("/api/drawings/{id}/sheets", { params: { path: { id: drawingId } }, body: { outline } }))),
    addView: (sheetId: number, outline: number[][], role: ViewRole = "PLAN") =>
      run(() => unwrap(api.POST("/api/sheets/{id}/views", { params: { path: { id: sheetId } }, body: { role, outline } }))),
    moveSheet: (sheetId: number, outline: number[][]) =>
      run(() => unwrap(api.PUT("/api/sheets/{id}/outline", { params: { path: { id: sheetId } }, body: { outline } }))),
    moveView: (viewId: number, outline: number[][]) =>
      run(() => unwrap(api.PUT("/api/drawing-views/{id}/outline", { params: { path: { id: viewId } }, body: { outline } }))),
  };
}

type Removal = { kind: "sheet" | "view"; id: number; name: string; elements: number };

export function useRemoval(setId: number, onRemoved?: (kind: "sheet" | "view", id: number) => void) {
  const queryClient = useQueryClient();
  const [asking, setAsking] = useState<Removal | null>(null);

  const remove = async ({ kind, id, elements }: Removal) => {
    const withElements = elements > 0;
    try {
      if (kind === "sheet") {
        await unwrap(api.DELETE("/api/sheets/{id}", { params: { path: { id }, query: { withElements } } }));
      } else {
        await unwrap(api.DELETE("/api/drawing-views/{id}", { params: { path: { id }, query: { withElements } } }));
      }
      onRemoved?.(kind, id);
      if (withElements) toast.info("Se quitaron sus elementos procesados: procesa de nuevo al confirmar las láminas");
    } catch (e) {
      fail(e);
    }
    await queryClient.invalidateQueries({ queryKey: sheetsKey(setId) });
  };

  const ask = (item: Removal) => {
    if (item.kind === "view" && item.elements === 0) void remove(item);
    else setAsking(item);
  };

  const dialog = (
    <AlertDialog open={asking != null} onOpenChange={(open) => !open && setAsking(null)}>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>
            ¿Quitar {asking?.kind === "sheet" ? "la lámina" : "la vista"} «{asking?.name}»?
          </AlertDialogTitle>
          <AlertDialogDescription>
            {asking?.kind === "sheet" && "Se quitan también sus vistas. "}
            {asking && asking.elements > 0
              ? `Tiene ${asking.elements} elementos ya procesados: se borran y el metrado se recalcula. Procesa de nuevo para que la IA los ubique en las láminas corregidas.`
              : "Todavía no tiene elementos procesados."}
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>Cancelar</AlertDialogCancel>
          <AlertDialogAction variant="destructive" onClick={() => asking && void remove(asking)}>
            Quitar
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );

  return { ask, dialog };
}
