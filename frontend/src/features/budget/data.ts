import { useQuery } from "@tanstack/react-query";

import { api, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { floorLevelName } from "@/lib/floors";

import type { Budget, BudgetChapter, BudgetContext, BudgetIndex, BudgetItem, SourceLine } from "./types";

type Schemas = components["schemas"];
type RawChapter = Schemas["Chapter"] & { chapters?: RawChapter[] };

export const budgetKey = (budgetId: number) => ["budget", budgetId] as const;

function required<T>(value: T | undefined | null, field: string): T {
  if (value === undefined || value === null) throw new Error(`Missing ${field} in the answer of the backend`);
  return value;
}

function item(i: Schemas["Item"]): BudgetItem {
  return {
    id: required(i.id, "item id"),
    number: i.number ?? "",
    workItemId: required(i.workItemId, "workItemId"),
    catalogCode: i.catalogCode ?? "",
    name: i.name ?? "",
    unit: i.unit ?? "",
    quantity: i.quantity ?? 0,
    unitCost: i.unitCost ?? 0,
    subtotal: i.subtotal ?? 0,
    origin: i.origin ?? "MANUAL",
    takeoffItemIds: i.takeoffItemIds ?? [],
    suggestionRuleId: i.suggestionRuleId ?? null,
  };
}

function chapter(c: RawChapter): BudgetChapter {
  return {
    id: required(c.id, "chapter id"),
    number: c.number ?? "",
    code: c.code ?? null,
    name: c.name ?? "",
    level: c.level ?? 1,
    sortOrder: c.sortOrder ?? 0,
    subtotal: c.subtotal ?? 0,
    items: (c.items ?? []).map(item),
    chapters: (c.chapters ?? []).map(chapter),
  };
}

export function budget(b: Schemas["BudgetView"]): Budget {
  return {
    id: required(b.id, "budget id"),
    takeoffId: required(b.takeoffId, "takeoffId"),
    version: b.version ?? 1,
    generatedAt: b.generatedAt ?? null,
    overheadPercentage: b.overheadPercentage ?? 0,
    profitPercentage: b.profitPercentage ?? 0,
    vatPercentage: b.vatPercentage ?? 0,
    minProfitPercentage: b.minProfitPercentage ?? 0,
    directCost: b.directCost ?? 0,
    overheadAmount: b.overheadAmount ?? 0,
    profitAmount: b.profitAmount ?? 0,
    subtotal: b.subtotal ?? 0,
    vatAmount: b.vatAmount ?? 0,
    total: b.total ?? 0,
    withinMargin: b.withinMargin ?? false,
    chapters: ((b.chapters ?? []) as RawChapter[]).map(chapter),
    exclusions: (b.exclusions ?? []).map((x) => ({
      id: required(x.id, "exclusion id"),
      takeoffItemId: x.takeoffItemId ?? null,
      suggestionRuleId: x.suggestionRuleId ?? null,
      description: x.description ?? "",
      reason: x.reason ?? "",
      excludedAt: x.excludedAt ?? null,
    })),
    pendingSuggestions: (b.pendingSuggestions ?? []).map((s) => ({
      suggestionRuleId: s.suggestionRuleId ?? 0,
      description: s.description ?? "",
      chapterCode: s.chapterCode ?? "",
      unit: s.unit ?? "",
      quantity: s.quantity ?? 0,
      reason: s.reason === "WITHOUT_UNIT_COST" ? "WITHOUT_UNIT_COST" : "NOT_IN_CATALOG",
    })),
    alerts: (b.alerts ?? []).map((a) => ({ level: a.level ?? "WARNING", code: a.code ?? "", message: a.message ?? "" })),
  };
}

export function indexBudget(b: Budget): BudgetIndex {
  const index: BudgetIndex = { items: new Map(), chapters: new Map(), chapterOfItem: new Map(), parentOf: new Map() };
  const walk = (list: BudgetChapter[], parent: BudgetChapter | null) => {
    for (const c of list) {
      index.chapters.set(c.id, c);
      if (parent) index.parentOf.set(c.id, parent);
      for (const i of c.items) {
        index.items.set(i.id, i);
        index.chapterOfItem.set(i.id, c);
      }
      walk(c.chapters, c);
    }
  };
  walk(b.chapters, null);
  return index;
}

export function useBudget(budgetId: number) {
  return useQuery({
    queryKey: budgetKey(budgetId),
    queryFn: async () => budget(await unwrap(api.GET("/api/budgets/{id}", { params: { path: { id: budgetId } } }))),
  });
}

export function useBudgetContext(takeoffId: number | undefined) {
  return useQuery({
    queryKey: ["budget-context", takeoffId],
    enabled: takeoffId != null,
    queryFn: async (): Promise<BudgetContext> => {
      const takeoff = await unwrap(api.GET("/api/takeoffs/{id}", { params: { path: { id: takeoffId! } } }));
      const drawingSetId = required(takeoff.drawingSetId, "drawingSetId");
      const set = await unwrap(api.GET("/api/drawing-sets/{id}", { params: { path: { id: drawingSetId } } }));
      const projectId = required(set.projectId, "projectId");
      const project = await unwrap(api.GET("/api/projects/{id}", { params: { path: { id: projectId } } }));
      const lines = new Map<number, SourceLine>();
      for (const s of takeoff.sections ?? []) {
        for (const l of s.lines ?? []) {
          const id = required(l.id, "line id");
          lines.set(id, {
            id,
            measure: l.measure ?? "",
            elementClass: l.elementClass ?? "OTHER",
            workItemName: l.workItemName ?? "",
            unit: l.unit ?? "",
            quantity: l.quantity ?? 0,
            wasteApplied: l.wasteApplied ?? 0,
            elementIds: l.elementIds ?? [],
          });
        }
      }
      return {
        projectId,
        projectName: project.name ?? "",
        delivered: project.status === "DELIVERED",
        drawingSetId,
        drawingSetVersion: set.version ?? 1,
        lines,
      };
    },
  });
}

export type Amounts = { labor: number; materials: number; equipment: number; withoutBreakdown: number; partial: number };
export type FloorSummary = {
  directCost: number;
  floors: { floorLevel: string | null; chapters: { chapterId: number; number: string; code: string | null; name: string; amounts: Amounts }[]; total: Amounts }[];
  total: Amounts;
};

const amounts = (a: Schemas["Amounts"] | undefined): Amounts => ({
  labor: a?.labor ?? 0,
  materials: a?.materials ?? 0,
  equipment: a?.equipment ?? 0,
  withoutBreakdown: a?.withoutBreakdown ?? 0,
  partial: a?.partial ?? 0,
});

export const floorsKey = (budgetId: number) => ["budget-floors", budgetId] as const;

export function useFloorSummary(budgetId: number, enabled: boolean) {
  return useQuery({
    queryKey: floorsKey(budgetId),
    enabled,
    queryFn: async (): Promise<FloorSummary> => {
      const s = await unwrap(api.GET("/api/budgets/{id}/summary", { params: { path: { id: budgetId }, query: { by: "floor" } } }));
      return {
        directCost: s.directCost ?? 0,
        floors: (s.floors ?? []).map((f) => ({
          floorLevel: f.floorLevel ?? null,
          chapters: (f.chapters ?? []).map((c) => ({ chapterId: c.chapterId ?? 0, number: c.number ?? "", code: c.code ?? null, name: c.name ?? "", amounts: amounts(c.amounts) })),
          total: amounts(f.total),
        })),
        total: amounts(s.total),
      };
    },
  });
}

export function floorName(floorLevel: string | null): string {
  return floorLevel ? floorLevelName(floorLevel) : "General";
}
