import { useQuery } from "@tanstack/react-query";

import { api, ApiError, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import type { Discipline } from "@/lib/classes";

import { parseDrawing } from "./drawing";
import type { Point } from "./geometry";
import type {
  Changes,
  DetectedElement,
  ElementType,
  MissingData,
  Drawing,
  HeightSuggestion,
  Sheet,
  TakeoffAlert,
  TakeoffLine,
  TakeoffRule,
  View,
  ViewRole,
  Workspace,
} from "./types";

type Schemas = components["schemas"];

export const workspaceKey = (drawingSetId: number) => ["takeoff-workspace", drawingSetId] as const;

function required<T>(value: T | undefined | null, field: string): T {
  if (value === undefined || value === null) throw new Error(`Missing ${field} in the answer of the backend`);
  return value;
}

const points = (outline: number[][] | undefined): Point[] => (outline ?? []).map(([x, y]) => [x, y] as Point);

export function element(e: Schemas["ElementDetails"]): DetectedElement {
  return {
    id: required(e.id, "element id"),
    viewId: required(e.drawingViewId, "drawingViewId"),
    elementClass: required(e.elementClass, "elementClass"),
    proposedClass: e.proposedClass ?? e.elementClass ?? "OTHER",
    confidence: e.confidence ?? 0,
    reviewStatus: e.reviewStatus ?? "OK",
    reviewed: e.reviewed ?? false,
    warning: e.warning ?? null,
    handles: e.handles ?? [],
    outline: points(e.outline),
    proposedOutline: points(e.proposedOutline),
    baseQuantity: e.baseQuantity ?? null,
    baseUnit: e.baseUnit ?? null,
    sourceLayer: e.sourceLayer ?? null,
    blockName: e.blockName ?? null,
    unknownGroup: e.unknownGroup ?? null,
    alternatives: (e.alternatives ?? []).map((a) => ({ elementClass: a.elementClass ?? "OTHER", confidence: a.confidence ?? 0 })),
    height: e.parameters?.height ?? null,
    thickness: e.parameters?.thickness ?? null,
    floorLevel: e.parameters?.floorLevel ?? null,
    chosenWorkItems: (e.chosenWorkItems ?? []).map((w) => ({ takeoffRuleId: w.takeoffRuleId ?? 0, workItemId: w.workItemId ?? 0 })),
    elementTypeId: e.elementTypeId ?? null,
    typeProposed: e.typeProposed ?? false,
    typeReason: e.typeReason ?? null,
    missingData: (e.missingData ?? []).filter((m): m is MissingData => m === "HEIGHT" || m === "THICKNESS" || m === "TYPE"),
  };
}

export function drawings(answer: Schemas["DrawingSheets"][]): { drawings: Drawing[]; views: Map<number, View> } {
  const views = new Map<number, View>();
  const list = answer.map((d) => {
    const drawingId = required(d.drawingId, "drawingId");
    const sheets = (d.sheets ?? []).map((s) => {
      const sheet: Sheet = {
        id: required(s.id, "sheet id"),
        drawingId,
        code: s.code ?? null,
        name: s.name ?? null,
        discipline: (s.discipline as Discipline | undefined) ?? null,
        outline: points(s.outline),
        views: [],
      };
      sheet.views = (s.views ?? []).map((v) => {
        const view: View = {
          id: required(v.id, "view id"),
          title: v.title ?? null,
          role: (v.role as ViewRole | undefined) ?? "OTHER",
          discipline: (v.effectiveDiscipline as Discipline | undefined) ?? null,
          floorLevel: v.floorLevel ?? null,
          floorLevelTo: v.floorLevelTo ?? null,
          scale: v.scale ?? null,
          outline: points(v.outline),
          sheet,
        };
        views.set(view.id, view);
        return view;
      });
      return sheet;
    });
    return { id: drawingId, fileName: d.fileName ?? "", sheets };
  });
  return { drawings: list, views };
}

function lines(sheet: Schemas["TakeoffSheet"] | null): TakeoffLine[] {
  return (sheet?.sections ?? []).flatMap((s) =>
    (s.lines ?? []).map((l) => ({
      key: l.addedTakeoffLineId != null ? `A${l.addedTakeoffLineId}:${l.workItemId}` : `${l.takeoffRuleId}:${l.workItemId}`,
      id: required(l.id, "line id"),
      takeoffRuleId: l.takeoffRuleId ?? 0,
      measure: l.measure ?? "",
      elementClass: l.elementClass ?? "OTHER",
      workItemId: l.workItemId ?? 0,
      catalogCode: l.catalogCode ?? "",
      workItemName: l.workItemName ?? "",
      unit: l.unit ?? "",
      quantity: l.quantity ?? 0,
      wasteApplied: l.wasteApplied ?? 0,
      elementIds: l.elementIds ?? [],
      discipline: (s.discipline as Discipline | undefined) ?? "ARCHITECTURE",
      calculatedQuantity: l.calculatedQuantity ?? l.quantity ?? 0,
      removed: l.removed ?? false,
      addedTakeoffLineId: l.addedTakeoffLineId ?? null,
      corrected: l.corrected ?? false,
    })),
  );
}

function alerts(sheet: Schemas["TakeoffSheet"] | null): TakeoffAlert[] {
  return (sheet?.alerts ?? []).map((a) => ({
    level: a.level ?? "WARNING",
    code: a.code ?? "",
    message: a.message ?? "",
    elementId: a.elementId ?? null,
    takeoffRuleId: a.takeoffRuleId ?? null,
    validationRuleId: a.validationRuleId ?? null,
  }));
}

function changes(c: Schemas["DrawingSetChanges"]): Changes {
  return {
    previousDrawingSetId: c.previousDrawingSetId ?? null,
    previousVersion: c.previousVersion ?? null,
    partial: c.partial ?? false,
    unchanged: c.unchanged ?? 0,
    modified: c.modified ?? 0,
    added: c.added ?? 0,
    removed: c.removed ?? 0,
    elements: (c.elements ?? []).map((x) => ({
      id: x.id ?? 0,
      previousElementId: x.previousElementId ?? null,
      change: (x.change as "NEW" | "MODIFIED" | "REMOVED" | undefined) ?? "MODIFIED",
      elementClass: x.elementClass ?? "OTHER",
      sourceLayer: x.sourceLayer ?? null,
    })),
    lines: (c.lines ?? []).map((l) => ({
      takeoffRuleId: l.takeoffRuleId ?? 0,
      measure: l.measure ?? "",
      elementClass: l.elementClass ?? "OTHER",
      workItemName: l.workItemName ?? "",
      unit: l.unit ?? "",
      previousQuantity: l.previousQuantity ?? 0,
      currentQuantity: l.currentQuantity ?? 0,
      difference: l.difference ?? 0,
    })),
  };
}

async function orNull<T>(request: Promise<T>): Promise<T | null> {
  try {
    return await request;
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }
}

function takeoffParts(sheet: Schemas["TakeoffSheet"] | null) {
  const takeoffLines = lines(sheet);
  const linesOfElement = new Map<number, number[]>();
  for (const line of takeoffLines) {
    for (const id of line.elementIds) linesOfElement.set(id, [...(linesOfElement.get(id) ?? []), line.id]);
  }
  const takeoffAlerts = alerts(sheet);
  const alertsOfElement = new Map<number, TakeoffAlert[]>();
  for (const a of takeoffAlerts) {
    if (a.elementId != null) alertsOfElement.set(a.elementId, [...(alertsOfElement.get(a.elementId) ?? []), a]);
  }
  const pendingLines = (sheet?.pendingLines ?? []).map((p) => ({
    takeoffRuleId: p.takeoffRuleId ?? 0,
    measure: p.measure ?? "",
    elementClass: p.elementClass ?? "",
    unit: p.unit ?? "",
    itemGroupCode: p.itemGroupCode ?? "",
    quantity: Number(p.quantity ?? 0),
    elementIds: p.elementIds ?? [],
  }));
  return { lines: takeoffLines, linesOfElement, alerts: takeoffAlerts, alertsOfElement, pendingLines };
}

export async function withChangedElements(ws: Workspace, changed: Schemas["ElementDetails"][]): Promise<Workspace> {
  const path = { params: { path: { id: ws.drawingSetId } } };
  const sheet = await orNull(unwrap(api.GET("/api/drawing-sets/{id}/takeoff", path)));
  const updated = new Map(changed.map(element).map((e) => [e.id, e]));
  const elements = ws.elements.map((e) => updated.get(e.id) ?? e);
  for (const e of updated.values()) {
    if (!ws.elementsById.has(e.id)) elements.push(e);
  }
  return {
    ...ws,
    takeoffId: sheet?.id ?? null,
    approved: sheet?.status === "APPROVED",
    approvedAt: sheet?.approvedAt ?? null,
    elements,
    elementsById: new Map(elements.map((e) => [e.id, e])),
    ...takeoffParts(sheet),
  };
}

async function loadWorkspace(drawingSetId: number): Promise<Workspace> {
  const path = { params: { path: { id: drawingSetId } } };
  const set = await unwrap(api.GET("/api/drawing-sets/{id}", path));
  const projectId = required(set.projectId, "projectId");
  const [project, versions, sheets, elementList, sheet, ruleList, heightList, changeList, job, typeList] = await Promise.all([
    unwrap(api.GET("/api/projects/{id}", { params: { path: { id: projectId } } })),
    unwrap(api.GET("/api/projects/{projectId}/drawing-sets", { params: { path: { projectId } } })),
    unwrap(api.GET("/api/drawing-sets/{id}/sheets", path)),
    unwrap(api.GET("/api/drawing-sets/{id}/elements", path)),
    orNull(unwrap(api.GET("/api/drawing-sets/{id}/takeoff", path))),
    unwrap(api.GET("/api/catalog/takeoff-rules")),
    unwrap(api.GET("/api/drawing-sets/{id}/height-suggestions", path)),
    orNull(unwrap(api.GET("/api/drawing-sets/{id}/changes", path))),
    orNull(unwrap(api.GET("/api/drawing-sets/{id}/process/status", path))),
    unwrap(api.GET("/api/catalog/element-types")),
  ]);

  const { drawings: drawingList, views } = drawings(sheets);
  const elements = elementList.map(element);
  const rules = new Map<number, TakeoffRule>(
    ruleList.map((r) => [
      required(r.id, "rule id"),
      {
        id: r.id!,
        elementTypeId: r.elementTypeId ?? 0,
        elementClass: r.elementClass ?? "",
        measure: r.measure ?? "",
        formula: required(r.formula, "formula"),
        unit: r.unit ?? "",
        itemGroupCode: r.itemGroupCode ?? "",
        ratio: r.ratio ?? null,
      },
    ]),
  );
  const elementTypes = new Map<number, ElementType>(
    typeList.map((t) => [
      required(t.id, "type id"),
      { id: t.id!, code: t.code ?? "", elementClass: t.elementClass ?? "", name: t.name ?? "", isDefault: t.isDefault ?? false },
    ]),
  );
  const heights: HeightSuggestion[] = heightList.map((h) => ({
    viewId: h.drawingViewId ?? 0,
    sheetCode: h.sheetCode ?? "",
    viewTitle: h.viewTitle ?? "",
    floorLevel: h.floorLevel ?? null,
    elementClass: h.elementClass ?? "OTHER",
    height: h.height ?? null,
    thickness: h.thickness ?? null,
    source: h.source ?? "",
  }));

  return {
    drawingSetId,
    version: set.version ?? 1,
    projectId,
    projectName: project.name ?? "",
    takeoffId: sheet?.id ?? null,
    approved: sheet?.status === "APPROVED",
    approvedAt: sheet?.approvedAt ?? null,
    drawings: drawingList,
    views,
    elements,
    elementsById: new Map(elements.map((e) => [e.id, e])),
    ...takeoffParts(sheet),
    rules,
    elementTypes,
    heights,
    changes: changeList ? changes(changeList) : null,
    onlyKeptViews: job?.onlyKeptViews ?? false,
    versions: versions
      .map((s) => ({ drawingSetId: s.id ?? 0, version: s.version ?? 0 }))
      .sort((a, b) => a.version - b.version),
  };
}

export function useWorkspace(drawingSetId: number) {
  return useQuery({
    queryKey: workspaceKey(drawingSetId),
    queryFn: () => loadWorkspace(drawingSetId),
    structuralSharing: false,
  });
}

export function useLayouts(drawingId: number | null) {
  return useQuery({
    queryKey: ["drawing-layouts", drawingId],
    enabled: drawingId != null,
    staleTime: Infinity,
    queryFn: () => unwrap(api.GET("/api/drawings/{id}/layouts", { params: { path: { id: drawingId! } } })),
  });
}

export function useLayoutDrawing(drawingId: number, index: number) {
  return useQuery({
    queryKey: ["drawing-layout", drawingId, index],
    staleTime: Infinity,
    queryFn: async () => {
      const { data, response } = await api.GET("/api/drawings/{id}/layouts/{index}/svg", {
        params: { path: { id: drawingId, index } },
        parseAs: "text",
      });
      const drawing = response.ok && data != null ? parseDrawing(data as string) : null;
      if (!drawing) throw new ApiError(response.status, undefined);
      return drawing;
    },
  });
}

export function useDrawing(drawingId: number | null) {
  return useQuery({
    queryKey: ["drawing-svg", drawingId],
    enabled: drawingId != null,
    staleTime: Infinity,
    queryFn: async () => {
      const { data, response } = await api.GET("/api/drawings/{id}/svg", {
        params: { path: { id: drawingId! } },
        parseAs: "text",
      });
      if (!response.ok || data == null) throw new ApiError(response.status, undefined);
      const drawing = parseDrawing(data as string);
      if (!drawing) throw new ApiError(response.status, undefined);
      return drawing;
    },
  });
}
