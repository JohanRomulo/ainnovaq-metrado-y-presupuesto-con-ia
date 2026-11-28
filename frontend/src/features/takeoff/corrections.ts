"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback, useEffect, useRef, useState } from "react";
import { toast } from "sonner";

import { api, ApiError, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { errorMessage } from "@/lib/messages";

import { withChangedElements, workspaceKey } from "./data";
import type { TakeoffFormula, Workspace } from "./types";
import { useUndoStore } from "./undo-store";
import { enqueue } from "./save-queue";

type Schemas = components["schemas"];
export type CorrectionResult = Schemas["CorrectionResult"];
export type Corrections = Schemas["Corrections"];

export type AdjustBody = { elementIds: number[]; takeoffRuleId: number; excluded?: boolean; sides?: number[]; faces?: number; ratio?: number; reset?: boolean };
export type SupportRowBody = {
  takeoffRuleId?: number;
  addedTakeoffLineId?: number;
  workItemId?: number;
  description: string;
  times: number;
  length?: number;
  width?: number;
  height?: number;
  kgPerM?: number;
  deduction?: boolean;
};
export type AddedLineBody = { workItemId: number; formula: TakeoffFormula; ratio?: number; chapterCode?: string; elementIds: number[] };

export type Correction =
  | { kind: "adjust"; body: AdjustBody }
  | { kind: "remove"; takeoffRuleId: number; removed: boolean }
  | { kind: "addRow"; body: SupportRowBody }
  | { kind: "deleteRow"; rowId: number }
  | { kind: "addLine"; body: AddedLineBody }
  | { kind: "deleteLine"; lineId: number };

const LABELS: Record<Correction["kind"], string> = {
  adjust: "corrección de la partida",
  remove: "quitar o restaurar la partida",
  addRow: "fila de sustento",
  deleteRow: "borrar la fila de sustento",
  addLine: "partida agregada",
  deleteLine: "borrar la partida agregada",
};

export const correctionsKey =(drawingSetId: number) => ["takeoff-corrections", drawingSetId] as const;

export function useCorrections(ws: Workspace, enabled = true) {
  return useQuery({
    enabled,
    queryKey: correctionsKey(ws.drawingSetId),
    queryFn: () => unwrap(api.GET("/api/drawing-sets/{id}/corrections", { params: { path: { id: ws.drawingSetId } } })),
    staleTime: 30_000,
  });
}

function send(drawingSetId: number, c: Correction, preview: boolean): Promise<CorrectionResult> {
  return enqueue(drawingSetId, () => sendNow(drawingSetId, c, preview));
}

function sendNow(drawingSetId: number, c: Correction, preview: boolean): Promise<CorrectionResult> {
  const query = { preview };
  switch (c.kind) {
    case "adjust":
      return unwrap(api.POST("/api/drawing-sets/{id}/corrections/adjust", { params: { path: { id: drawingSetId }, query }, body: c.body }));
    case "remove":
      return unwrap(
        api.PUT("/api/drawing-sets/{id}/corrections/removed-rules/{ruleId}", {
          params: { path: { id: drawingSetId, ruleId: c.takeoffRuleId }, query },
          body: { removed: c.removed },
        }),
      );
    case "addRow":
      return unwrap(api.POST("/api/drawing-sets/{id}/corrections/support-rows", { params: { path: { id: drawingSetId }, query }, body: c.body }));
    case "deleteRow":
      return unwrap(api.DELETE("/api/drawing-sets/{id}/corrections/support-rows/{rowId}", { params: { path: { id: drawingSetId, rowId: c.rowId }, query } }));
    case "addLine":
      return unwrap(api.POST("/api/drawing-sets/{id}/corrections/added-lines", { params: { path: { id: drawingSetId }, query }, body: c.body }));
    case "deleteLine":
      return unwrap(api.DELETE("/api/drawing-sets/{id}/corrections/added-lines/{lineId}", { params: { path: { id: drawingSetId, lineId: c.lineId }, query } }));
  }
}

function fetchCorrections(drawingSetId: number): Promise<Corrections> {
  return unwrap(api.GET("/api/drawing-sets/{id}/corrections", { params: { path: { id: drawingSetId } } }));
}

type AdjustmentView = Schemas["AdjustmentView"];
type SupportRowView = Schemas["SupportRowView"];

const adjustmentKey = (a: AdjustmentView) => `${a.elementId}:${a.takeoffRuleId}`;
const sameAdjustment = (a: AdjustmentView, b: AdjustmentView) =>
  !!a.excluded === !!b.excluded && (a.faces ?? null) === (b.faces ?? null) && (a.ratio ?? null) === (b.ratio ?? null) && JSON.stringify(a.sides ?? null) === JSON.stringify(b.sides ?? null);

function rowBody(r: SupportRowView, addedTakeoffLineId?: number): SupportRowBody {
  return {
    takeoffRuleId: addedTakeoffLineId == null ? r.takeoffRuleId : undefined,
    addedTakeoffLineId,
    workItemId: addedTakeoffLineId == null ? r.workItemId : undefined,
    description: r.description ?? "",
    times: r.times ?? 1,
    length: r.length ?? undefined,
    width: r.width ?? undefined,
    height: r.height ?? undefined,
    kgPerM: r.kgPerM ?? undefined,
    deduction: r.deduction,
  };
}

export function inverseOf(drawingSetId: number, before: Corrections, after: Corrections): (() => Promise<unknown>) | null {
  const steps: (() => Promise<unknown>)[] = [];
  const run = (c: Correction) => () => send(drawingSetId, c, false);
  const ids = (list: { id?: number }[] | undefined) => new Set((list ?? []).map((x) => x.id));
  const rowsBefore = before.supportRows ?? [];
  const rowsAfter = after.supportRows ?? [];
  const linesBefore = before.addedLines ?? [];
  const linesAfter = after.addedLines ?? [];
  const rowIdsBefore = ids(rowsBefore);
  const lineIdsBefore = ids(linesBefore);
  const lineIdsAfter = ids(linesAfter);

  for (const r of rowsAfter) if (!rowIdsBefore.has(r.id) && (r.addedTakeoffLineId == null || lineIdsBefore.has(r.addedTakeoffLineId))) steps.push(run({ kind: "deleteRow", rowId: r.id! }));
  for (const l of linesAfter) if (!lineIdsBefore.has(l.id)) steps.push(run({ kind: "deleteLine", lineId: l.id! }));
  for (const l of linesBefore) {
    if (lineIdsAfter.has(l.id)) continue;
    steps.push(async () => {
      const result = await send(drawingSetId, { kind: "addLine", body: { workItemId: l.workItemId!, formula: l.formula as TakeoffFormula, ratio: l.ratio ?? undefined, chapterCode: l.chapterCode, elementIds: l.elementIds ?? [] } }, false);
      const newId = result.lines?.find((x) => x.addedTakeoffLineId != null)?.addedTakeoffLineId;
      if (newId == null) return;
      for (const r of rowsBefore.filter((x) => x.addedTakeoffLineId === l.id)) await send(drawingSetId, { kind: "addRow", body: rowBody(r, newId) }, false);
    });
  }
  const rowIdsAfter = ids(rowsAfter);
  for (const r of rowsBefore) {
    if (rowIdsAfter.has(r.id)) continue;
    if (r.addedTakeoffLineId != null && !lineIdsAfter.has(r.addedTakeoffLineId)) continue; // comes back with its line
    steps.push(run({ kind: "addRow", body: rowBody(r, r.addedTakeoffLineId ?? undefined) }));
  }

  const removedBefore = new Set((before.removed ?? []).map((r) => r.takeoffRuleId));
  const removedAfter = new Set((after.removed ?? []).map((r) => r.takeoffRuleId));
  for (const id of removedAfter) if (!removedBefore.has(id)) steps.push(run({ kind: "remove", takeoffRuleId: id!, removed: false }));
  for (const id of removedBefore) if (!removedAfter.has(id)) steps.push(run({ kind: "remove", takeoffRuleId: id!, removed: true }));

  const adjBefore = new Map((before.adjustments ?? []).map((a) => [adjustmentKey(a), a]));
  const adjAfter = new Map((after.adjustments ?? []).map((a) => [adjustmentKey(a), a]));
  const changed = new Map<number, number[]>();
  for (const key of new Set([...adjBefore.keys(), ...adjAfter.keys()])) {
    const b = adjBefore.get(key);
    const a = adjAfter.get(key);
    if (a && b && sameAdjustment(a, b)) continue;
    const { elementId, takeoffRuleId } = (a ?? b)!;
    changed.set(takeoffRuleId!, [...(changed.get(takeoffRuleId!) ?? []), elementId!]);
  }
  for (const [takeoffRuleId, elementIds] of changed) {
    steps.push(async () => {
      if (elementIds.some((id) => adjAfter.has(`${id}:${takeoffRuleId}`))) await send(drawingSetId, { kind: "adjust", body: { elementIds: elementIds.filter((id) => adjAfter.has(`${id}:${takeoffRuleId}`)), takeoffRuleId, reset: true } }, false);
      for (const id of elementIds) {
        const b = adjBefore.get(`${id}:${takeoffRuleId}`);
        if (!b) continue;
        const partial = b.sides != null || b.faces != null || b.ratio != null;
        await send(drawingSetId, { kind: "adjust", body: { elementIds: [id], takeoffRuleId, excluded: b.excluded ? true : undefined, sides: b.sides ?? undefined, faces: b.faces ?? undefined, ratio: b.ratio ?? undefined, ...(partial || b.excluded ? {} : { reset: true }) } }, false);
      }
    });
  }

  if (steps.length === 0) return null;
  return async () => {
    for (const step of steps) await step();
  };
}

export function correctionError(e: unknown): string {
  if (e instanceof ApiError) return errorMessage(e.code) ?? e.message;
  return errorMessage(undefined);
}

export function useCorrection(ws: Workspace) {
  const queryClient = useQueryClient();
  const [preview, setPreview] = useState<CorrectionResult | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [previewOf, setPreviewOf] = useState<string | null>(null);
  const last = useRef(0);

  const simulate = useCallback(
    async (c: Correction) => {
      const n = ++last.current;
      setBusy(true);
      setProblem(null);
      try {
        const result = await send(ws.drawingSetId, c, true);
        if (n !== last.current) return;
        setPreview(result);
        setPreviewOf(JSON.stringify(c));
      } catch (e) {
        if (n !== last.current) return;
        setPreview(null);
        setPreviewOf(null);
        setProblem(correctionError(e));
      } finally {
        if (n === last.current) setBusy(false);
      }
    },
    [ws.drawingSetId],
  );

  const save = useCallback(
    async (c: Correction, done: string, label = LABELS[c.kind]): Promise<CorrectionResult | null> => {
      if (ws.approved) {
        toast.info("El metrado está aprobado: es de solo lectura");
        return null;
      }
      setBusy(true);
      try {
        const id = ws.drawingSetId;
        const before = await fetchCorrections(id);
        const result = await send(id, c, false);
        const after = await fetchCorrections(id);
        const inverse = inverseOf(id, before, after);
        if (inverse) {
          useUndoStore.getState().push({
            label,
            inverse: async () => {
              await inverse();
              await queryClient.invalidateQueries({ queryKey: correctionsKey(id) });
            },
          });
        }
        const current = queryClient.getQueryData<Workspace>(workspaceKey(ws.drawingSetId));
        queryClient.removeQueries({ queryKey: [...workspaceKey(ws.drawingSetId), "line"] });
        if (current) queryClient.setQueryData(workspaceKey(ws.drawingSetId), await withChangedElements(current, []));
        await queryClient.invalidateQueries({ queryKey: correctionsKey(ws.drawingSetId) });
        toast.success(done);
        return result;
      } catch (e) {
        setProblem(correctionError(e));
        toast.error(correctionError(e));
        return null;
      } finally {
        setBusy(false);
      }
    },
    [queryClient, ws.approved, ws.drawingSetId],
  );

  const reset = useCallback(() => {
    last.current++;
    setPreview(null);
    setPreviewOf(null);
    setProblem(null);
    setBusy(false);
  }, []);

  const seen = useCallback((c: Correction | null) => c != null && previewOf === JSON.stringify(c), [previewOf]);

  return { preview, problem, busy, simulate, save, reset, seen };
}

export function useAutoPreview(correction: Correction | null, simulate: (c: Correction) => Promise<void>, reset: () => void) {
  const key = correction ? JSON.stringify(correction) : null;
  useEffect(() => {
    reset();
    if (!key) return;
    const timer = window.setTimeout(() => void simulate(JSON.parse(key) as Correction), 350);
    return () => window.clearTimeout(timer);
  }, [key, simulate, reset]);
}

export function formulaFits(formula: TakeoffFormula, unit: string): boolean {
  const u = unit.toUpperCase();
  switch (formula) {
    case "PLAN_AREA_X_HEIGHT":
    case "LENGTH_X_WIDTH_X_HEIGHT":
      return u === "M3";
    case "LENGTH":
      return u === "M" || u === "ML";
    case "STEEL_BY_RATIO":
      return u === "KG";
    case "COUNT":
      return ["UND", "PTO", "PZA", "GLB", "JGO", "U"].includes(u);
    default:
      return u === "M2";
  }
}

export function rowMeasures(unit: string): { fields: ("length" | "width" | "height" | "kgPerM")[]; need: string } {
  switch (unit.toUpperCase()) {
    case "M3":
      return { fields: ["length", "width", "height"], need: "largo, ancho y alto" };
    case "M2":
      return { fields: ["length", "width", "height"], need: "dos de largo, ancho y alto" };
    case "M":
    case "ML":
      return { fields: ["length"], need: "el largo" };
    case "KG":
      return { fields: ["length", "kgPerM"], need: "el largo y los kg por metro" };
    default:
      return { fields: [], need: "solo las veces" };
  }
}
