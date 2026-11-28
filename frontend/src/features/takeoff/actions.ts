"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback } from "react";
import { toast } from "sonner";

import { api, ApiError, unwrap } from "@/lib/api/client";
import { className } from "@/lib/classes";
import { n2 } from "@/lib/format";
import { errorMessage } from "@/lib/messages";

import type { components } from "@/lib/api/schema";

import { withChangedElements, workspaceKey } from "./data";
import type { Point } from "./geometry";
import { missingHeight } from "./rules";
import { bundle, enqueue, useSaving } from "./save-queue";
import type { HeightSuggestion, PendingLine, TakeoffLine, Workspace } from "./types";
import { type UndoStep, useUndoStore } from "./undo-store";

type ElementDetails = components["schemas"]["ElementDetails"];

function changedElements(result: unknown): ElementDetails[] | null {
  const list = Array.isArray(result) ? result.flat(Infinity) : [result];
  const known = list.length > 0 && list.every((r) => typeof r === "object" && r !== null && "id" in r && "elementClass" in r);
  return known ? (list as ElementDetails[]) : null;
}

type Change = {
  elementClass?: string;
  confirm?: boolean;
  height?: number;
  thickness?: number;
  takeoffRuleId?: number;
  workItemId?: number;
  elementTypeId?: number;
  confirmType?: boolean;
};

export function withoutHeight(ws: Workspace, h: HeightSuggestion): number[] {
  return ws.elements.filter((e) => e.viewId === h.viewId && e.elementClass === h.elementClass && missingHeight(ws, e)).map((e) => e.id);
}

export function useElementActions(ws: Workspace) {
  const queryClient = useQueryClient();
  const busy = useSaving((s) => s.pending > 0);

  const execute = useCallback(
    async <T,>(requests: () => Promise<T>, done: string | ((result: T) => string), undo?: (result: T) => UndoStep | null): Promise<T | null> => {
      if (ws.approved) {
        toast.info("El metrado está aprobado: es de solo lectura");
        return null;
      }
      try {
        const result = await requests();
        const step = undo?.(result);
        if (step) useUndoStore.getState().push(step);
        queryClient.removeQueries({ queryKey: [...workspaceKey(ws.drawingSetId), "line"] });
        const changed = changedElements(result);
        const current = queryClient.getQueryData<Workspace>(workspaceKey(ws.drawingSetId));
        if (changed && current && !current.changes) {
          queryClient.setQueryData(workspaceKey(ws.drawingSetId), await withChangedElements(current, changed));
        } else {
          await queryClient.invalidateQueries({ queryKey: workspaceKey(ws.drawingSetId), exact: true });
        }
        toast.success(typeof done === "function" ? done(result) : done);
        return result;
      } catch (e) {
        toast.error(e instanceof ApiError ? e.message : errorMessage("NETWORK"));
        return null;
      }
    },
    [ws.approved, ws.drawingSetId, queryClient],
  );

  const run = useCallback(
    <T,>(requests: () => Promise<T>, done: string | ((result: T) => string), undo?: (result: T) => UndoStep | null): Promise<T | null> =>
      enqueue(ws.drawingSetId, () => execute(requests, done, undo)),
    [ws.drawingSetId, execute],
  );

  const batch = (ids: number[], change: Change) =>
    unwrap(api.POST("/api/drawing-sets/{id}/elements/batch", { params: { path: { id: ws.drawingSetId } }, body: { elementIds: ids, ...change } }));

  const send = (ids: number[], c: Change): Promise<ElementDetails | ElementDetails[]> => {
    if (ids.length > 1) return batch(ids, c);
    if (c.height !== undefined || c.thickness !== undefined) {
      return unwrap(api.PUT("/api/detected-elements/{id}/parameters", { params: { path: { id: ids[0] } }, body: { height: c.height, thickness: c.thickness } }));
    }
    return unwrap(api.PATCH("/api/detected-elements/{id}", { params: { path: { id: ids[0] } }, body: c }));
  };

  const sendGroups = async (groups: Map<string, { ids: number[]; change: Change }>) => {
    const answers = [];
    for (const { ids, change } of groups.values()) answers.push(await send(ids, change));
    return answers;
  };

  const classBack = (ids: number[], label: string): UndoStep => {
    const groups = new Map<string, { ids: number[]; change: Change }>();
    for (const id of ids) {
      const before = ws.elementsById.get(id)?.elementClass ?? "OTHER";
      const g = groups.get(before) ?? { ids: [], change: { elementClass: before } };
      g.ids.push(id);
      groups.set(before, g);
    }
    return { label, inverse: () => sendGroups(groups) };
  };

  const parametersBack = (ids: number[], height: number | null, thickness: number | null): UndoStep | null => {
    const groups = new Map<string, { ids: number[]; change: Change }>();
    for (const id of ids) {
      const e = ws.elementsById.get(id);
      if (!e) return null;
      const h = height != null ? e.height : undefined;
      const t = thickness != null ? e.thickness : undefined;
      if (h === null || t === null) return null;
      const key = `${h}:${t}`;
      const g = groups.get(key) ?? { ids: [], change: { height: h, thickness: t } };
      g.ids.push(id);
      groups.set(key, g);
    }
    return { label: "altura", inverse: () => sendGroups(groups) };
  };

  const correct = (ids: number[], elementClass: string, done: (count: number) => string, label: string) =>
    ids.length === 0
      ? Promise.resolve(null)
      : bundle(ws.drawingSetId, `class:${elementClass}`, ids, (all) =>
          execute(() => send(all, { elementClass }), done(all.length), () => classBack(all, label)),
        );

  const putOutline = (id: number, outline: Point[]) =>
    unwrap(api.PUT("/api/detected-elements/{id}/outline", { params: { path: { id } }, body: { outline } }));

  return {
    busy,
    choosePending: (p: PendingLine, workItemId: number, catalogCode: string, asDefault: boolean) =>
      run(
        async () => {
          if (asDefault) {
            await unwrap(api.PUT("/api/catalog/takeoff-rules/{id}", { params: { path: { id: p.takeoffRuleId } }, body: { defaultCatalogCode: catalogCode } }));
          }
          return batch(p.elementIds, { takeoffRuleId: p.takeoffRuleId, workItemId });
        },
        `${catalogCode} para ${p.elementIds.length} ${p.elementIds.length === 1 ? "elemento" : "elementos"}${asDefault ? " y como partida por defecto" : ""} · el metrado se recalcula`,
      ),
    correct: (ids: number[], elementClass: string) =>
      correct(
        ids,
        elementClass,
        (n) => (n > 1 ? `${n} elementos ahora son ${className(elementClass)} · el metrado se recalcula` : `Ahora es ${className(elementClass)} · el metrado se recalcula`),
        `clase a ${className(elementClass)}`,
      ),
    confirm: (ids: number[]) =>
      ids.length === 0
        ? Promise.resolve(null)
        : run(() => send(ids, { confirm: true }), ids.length > 1 ? `${ids.length} elementos confirmados` : "Confirmado como lo propuso la IA"),
    exclude: (ids: number[]) =>
      correct(ids, "OTHER", (n) => (n > 1 ? `${n} elementos excluidos del metrado` : "Excluido del metrado (se puede devolver)"), "excluir"),
    setParameters: (ids: number[], height: number | null, thickness: number | null) =>
      height == null && thickness == null
        ? (toast.info("Escribe la altura o el espesor en metros"), Promise.resolve(null))
        : run(
            () => send(ids, { height: height ?? undefined, thickness: thickness ?? undefined }),
            `Altura puesta en ${ids.length} ${ids.length === 1 ? "elemento" : "elementos"}`,
            () => parametersBack(ids, height, thickness),
          ),
    chooseWorkItem: (line: TakeoffLine, workItemId: number, name: string) =>
      run(
        () => unwrap(api.PUT("/api/takeoff-items/{id}/work-item", { params: { path: { id: line.id } }, body: { workItemId } })),
        `La fila ahora es ${name}`,
        () => ({
          label: "partida de la fila",
          inverse: async () => {
            const now = queryClient.getQueryData<Workspace>(workspaceKey(ws.drawingSetId));
            const current = now?.lines.find((l) => l.key === `${line.takeoffRuleId}:${workItemId}`);
            if (current) await unwrap(api.PUT("/api/takeoff-items/{id}/work-item", { params: { path: { id: current.id } }, body: { workItemId: line.workItemId } }));
          },
        }),
      ),
    chooseWorkItemFor: (ids: number[], line: TakeoffLine, workItemId: number, name: string) =>
      ids.length
        ? run(
            () => batch(ids, { takeoffRuleId: line.takeoffRuleId, workItemId }),
            `${ids.length} ${ids.length === 1 ? "elemento pasa" : "elementos pasan"} a ${name}`,
            () => ({ label: "partida de los elementos", inverse: () => batch(ids, { takeoffRuleId: line.takeoffRuleId, workItemId: line.workItemId }) }),
          )
        : Promise.resolve(null),
    confirmTypes: (ids: number[]) =>
      ids.length
        ? run(() => batch(ids, { confirmType: true }), ids.length === 1 ? "Tipo confirmado" : `${ids.length} tipos propuestos confirmados`)
        : Promise.resolve(null),
    chooseType: (ids: number[], elementTypeId: number, name: string) => {
      const before = new Map<number, number[]>();
      for (const id of ids) {
        const e = ws.elementsById.get(id);
        if (!e || e.elementTypeId == null || e.elementTypeId === elementTypeId) continue;
        before.set(e.elementTypeId, [...(before.get(e.elementTypeId) ?? []), id]);
      }
      return run(
        () => batch(ids, { elementTypeId }),
        ids.length === 1 ? `Tipo: ${name}` : `${ids.length} elementos ahora son ${name}`,
        () =>
          before.size
            ? {
                label: "tipo",
                inverse: async () => {
                  for (const [typeId, typeIds] of before) await batch(typeIds, { elementTypeId: typeId });
                },
              }
            : null,
      );
    },
    acceptHeights: (suggestions: HeightSuggestion[]) => {
      const pending = suggestions.map((h) => ({ h, ids: withoutHeight(ws, h) })).filter((p) => p.ids.length);
      const total = pending.reduce((n, p) => n + p.ids.length, 0);
      if (!total) return Promise.resolve(null);
      const [first] = pending;
      return run(
        async () => {
          const answers = [];
          for (const { h, ids } of pending) answers.push(await batch(ids, { height: h.height ?? undefined, thickness: h.thickness ?? undefined }));
          return answers;
        },
        pending.length === 1
          ? `${n2(first.h.height)} m para ${total} ${className(first.h.elementClass).toLowerCase()}s de ${first.h.viewTitle}`
          : `Alturas sugeridas aplicadas a ${total} elementos`,
      );
    },
    add: (viewId: number, elementClass: string, outline: Point[], baseQuantity: number, baseUnit: string, where: string) =>
      run(
        () => unwrap(api.POST("/api/drawing-views/{id}/elements", { params: { path: { id: viewId } }, body: { elementClass, outline, baseQuantity, baseUnit } })),
        `${className(elementClass)} agregado en ${where}. Sigue la herramienta: Esc para salir`,
        ({ id }) => (id == null ? null : { label: `agregar ${className(elementClass).toLowerCase()}`, inverse: () => send([id], { elementClass: "OTHER" }) }),
      ),
    changeOutline: (id: number, outline: Point[], done = "Forma cambiada · el metrado se recalcula") => {
      const e = ws.elementsById.get(id);
      const before = e?.outline ?? [];
      const firstOfAi = !!e && e.handles.length > 0 && e.proposedOutline.length === 0;
      return run(
        () => putOutline(id, outline),
        done,
        () => ({
          label: "forma",
          inverse: () => (firstOfAi ? unwrap(api.DELETE("/api/detected-elements/{id}/outline", { params: { path: { id } } })) : putOutline(id, before)),
        }),
      );
    },
    restoreOutline: (id: number) => {
      const edited = ws.elementsById.get(id)?.outline ?? [];
      return run(
        () => unwrap(api.DELETE("/api/detected-elements/{id}/outline", { params: { path: { id } } })),
        "Vuelve la forma que dio la IA",
        () => ({ label: "forma de la IA", inverse: () => putOutline(id, edited) }),
      );
    },
    undo: () => {
      const step = useUndoStore.getState().pop();
      if (!step) {
        toast.info("No hay nada que deshacer");
        return Promise.resolve(null);
      }
      return run(step.inverse, `Deshecho: ${step.label}`);
    },
  };
}

export type Contribution = {
  formula: string;
  length: number;
  width: number;
  height: number;
  planArea: number;
  perimeter: number;
  openings: number;
  volume: number;
  quantity: number;
  ratio: number | null;
};

export function useLineContributions(ws: Workspace, line: TakeoffLine | undefined) {
  return useQuery({
    queryKey: [...workspaceKey(ws.drawingSetId), "line", line?.id],
    enabled: !!line,
    queryFn: async () => {
      const list = await unwrap(api.GET("/api/takeoff-items/{id}/elements", { params: { path: { id: line!.id } } }));
      const byElement = new Map<number, Contribution>();
      for (const item of list) {
        const c = item.contribution;
        if (item.id == null || !c) continue;
        byElement.set(item.id, {
          formula: c.formula ?? "",
          length: c.length ?? 0,
          width: c.width ?? 0,
          height: c.height ?? 0,
          planArea: c.planArea ?? 0,
          perimeter: c.perimeter ?? 0,
          openings: c.openings ?? 0,
          volume: c.volume ?? 0,
          quantity: c.quantity ?? 0,
          ratio: c.ratio ?? null,
        });
      }
      return byElement;
    },
  });
}
