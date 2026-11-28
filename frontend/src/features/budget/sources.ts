import { useQuery } from "@tanstack/react-query";

import { api, unwrap } from "@/lib/api/client";

import { drawings as readDrawings, element as readElement } from "../takeoff/data";
import { isPlan } from "../takeoff/labels";
import type { DetectedElement, Drawing, View } from "../takeoff/types";

export type CatalogItem = {
  id: number;
  catalogCode: string;
  name: string;
  unit: string;
  cost: number | null;
};

export type Catalog = { items: CatalogItem[]; groupNames: Map<string, string> };

const PAGE = 200;

export function useCatalog(fresh = false) {
  return useQuery({
    queryKey: fresh ? ["budget-catalog", "fresh"] : ["budget-catalog"],
    staleTime: fresh ? 0 : 5 * 60_000,
    gcTime: fresh ? 0 : undefined,
    queryFn: async (): Promise<Catalog> => {
      const page = (n: number) => unwrap(api.GET("/api/catalog/work-items", { params: { query: { active: true, page: n, size: PAGE } } }));
      const [first, groups] = await Promise.all([page(0), unwrap(api.GET("/api/catalog/groups"))]);
      const rest = await Promise.all(Array.from({ length: Math.max(0, (first.totalPages ?? 1) - 1) }, (_, k) => page(k + 1)));
      const items = [first, ...rest].flatMap((p) =>
        (p.content ?? []).map((w) => ({
          id: w.id ?? 0,
          catalogCode: w.catalogCode ?? w.internalCode ?? "",
          name: w.name ?? "",
          unit: w.unit ?? "",
          cost: w.currentCost?.totalCost ?? null,
        })),
      );
      return { items, groupNames: new Map(groups.map((g) => [g.code ?? "", g.name ?? ""])) };
    },
  });
}

export type UnitCost = { id: number; date: string; source: string; labor: number; materials: number; equipment: number; total: number };

export function useUnitCosts(workItemId: number | null) {
  return useQuery({
    queryKey: ["unit-costs", workItemId],
    enabled: workItemId != null,
    queryFn: async (): Promise<UnitCost[]> => {
      const list = await unwrap(api.GET("/api/catalog/work-items/{id}/unit-costs", { params: { path: { id: workItemId! } } }));
      return list
        .map((c) => ({
          id: c.id ?? 0,
          date: c.date ?? "",
          source: c.source ?? "",
          labor: c.laborCost ?? 0,
          materials: c.materialsCost ?? 0,
          equipment: c.equipmentCost ?? 0,
          total: c.totalCost ?? 0,
        }))
        .sort((a, b) => a.date.localeCompare(b.date));
    },
  });
}

export type SuggestionSource = "FOOTPRINT_AREA" | "BUILT_AREA" | "FOUNDATION_VOLUME" | "FOOTING_PLAN_AREA" | "OPENING_PERIMETER" | "TAKEOFF_RULE" | "MANUAL";
export type SuggestionRule = { id: number; description: string; source: SuggestionSource; sourceElementClass: string | null; factor: number };

export function useSuggestionRules() {
  return useQuery({
    queryKey: ["budget-suggestion-rules"],
    staleTime: 5 * 60_000,
    queryFn: async () => {
      const list = await unwrap(api.GET("/api/catalog/budget-suggestion-rules"));
      return new Map<number, SuggestionRule>(
        list.map((r) => [
          r.id ?? 0,
          { id: r.id ?? 0, description: r.description ?? "", source: r.source ?? "MANUAL", sourceElementClass: r.sourceElementClass ?? null, factor: r.factor ?? 1 },
        ]),
      );
    },
  });
}

export function sourceClasses(rule: SuggestionRule): string[] {
  switch (rule.source) {
    case "FOOTPRINT_AREA":
    case "BUILT_AREA":
      return ["FLOOR"];
    case "FOUNDATION_VOLUME":
      return ["FOOTING", "STRIP_FOUNDATION"];
    case "FOOTING_PLAN_AREA":
      return ["FOOTING"];
    case "OPENING_PERIMETER":
      return ["DOOR", "WINDOW"];
    case "TAKEOFF_RULE":
      return rule.sourceElementClass ? [rule.sourceElementClass] : [];
    default:
      return [];
  }
}

export const SOURCE_TEXTS: Record<SuggestionSource, string> = {
  FOOTPRINT_AREA: "el área de la planta más grande",
  BUILT_AREA: "la suma de las áreas de las plantas",
  FOUNDATION_VOLUME: "el volumen de zapatas y cimientos",
  FOOTING_PLAN_AREA: "el área en planta de las zapatas",
  OPENING_PERIMETER: "el perímetro de puertas y ventanas",
  TAKEOFF_RULE: "una partida del metrado",
  MANUAL: "una cantidad que pones tú",
};

export type Plan = { drawings: Drawing[]; views: Map<number, View>; elements: DetectedElement[] };

export function usePlan(drawingSetId: number | undefined) {
  return useQuery({
    queryKey: ["budget-plan", drawingSetId],
    enabled: drawingSetId != null,
    staleTime: Infinity,
    structuralSharing: false,
    queryFn: async (): Promise<Plan> => {
      const path = { params: { path: { id: drawingSetId! } } };
      const [sheets, elements] = await Promise.all([
        unwrap(api.GET("/api/drawing-sets/{id}/sheets", path)),
        unwrap(api.GET("/api/drawing-sets/{id}/elements", path)),
      ]);
      const { drawings, views } = readDrawings(sheets);
      return { drawings, views, elements: elements.map(readElement) };
    },
  });
}

export function elementsOfItem(
  item: { origin: string; takeoffItemIds: number[]; suggestionRuleId: number | null },
  lines: Map<number, { elementIds: number[] }>,
  plan: Plan,
  rules: Map<number, SuggestionRule> | undefined,
): DetectedElement[] {
  if (item.origin === "TAKEOFF") {
    const ids = new Set(item.takeoffItemIds.flatMap((id) => lines.get(id)?.elementIds ?? []));
    return plan.elements.filter((e) => ids.has(e.id));
  }
  const rule = item.suggestionRuleId != null ? rules?.get(item.suggestionRuleId) : undefined;
  const classes = rule ? sourceClasses(rule) : [];
  if (!classes.length) return [];
  return plan.elements.filter((e) => classes.includes(e.elementClass) && isPlan(plan.views.get(e.viewId)));
}
