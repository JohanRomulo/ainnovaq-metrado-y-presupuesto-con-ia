import { type QueryClient, useQuery } from "@tanstack/react-query";

import { api, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";

export { type UnitCost, useUnitCosts } from "../budget/sources";

type Schemas = components["schemas"];
export type Group = { id: number; code: string; name: string; level: number; parentCode: string | null };

export type WorkItem = {
  id: number;
  groupId: number;
  groupCode: string;
  internalCode: string;
  catalogCode: string | null;
  name: string;
  unit: string;
  active: boolean;
  cost: number | null;
  costDate: string | null;
};

export const codeOf = (w: WorkItem) => w.catalogCode ?? w.internalCode;

export const UNITS = ["M2", "M3", "M", "ML", "KG", "UND", "PZA", "PTO", "JGO", "GLB"];

const PAGE = 200;

function workItem(w: Schemas["WorkItemResponse"]): WorkItem {
  return {
    id: w.id ?? 0,
    groupId: w.groupId ?? 0,
    groupCode: w.groupCode ?? "",
    internalCode: w.internalCode ?? "",
    catalogCode: w.catalogCode ?? null,
    name: w.name ?? "",
    unit: w.unit ?? "",
    active: w.active ?? false,
    cost: w.currentCost?.totalCost ?? null,
    costDate: w.currentCost?.date ?? null,
  };
}

export function useWorkItems() {
  return useQuery({
    queryKey: ["catalog-items"],
    queryFn: async (): Promise<WorkItem[]> => {
      const page = (n: number) => unwrap(api.GET("/api/catalog/work-items", { params: { query: { page: n, size: PAGE } } }));
      const first = await page(0);
      const rest = await Promise.all(Array.from({ length: Math.max(0, (first.totalPages ?? 1) - 1) }, (_, k) => page(k + 1)));
      return [first, ...rest].flatMap((p) => (p.content ?? []).map(workItem));
    },
  });
}

export function useGroups() {
  return useQuery({
    queryKey: ["catalog-groups"],
    staleTime: 60_000,
    queryFn: async (): Promise<Group[]> =>
      (await unwrap(api.GET("/api/catalog/groups"))).map((g) => ({
        id: g.id ?? 0,
        code: g.code ?? "",
        name: g.name ?? "",
        level: g.level ?? 1,
        parentCode: g.parentCode ?? null,
      })),
  });
}

export function refreshCatalog(queryClient: QueryClient, workItemId?: number) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: ["catalog-items"] }),
    queryClient.invalidateQueries({ queryKey: ["budget-catalog"] }),
    workItemId != null && queryClient.invalidateQueries({ queryKey: ["unit-costs", workItemId] }),
  ]);
}

export function parentCode(code: string): string | null {
  const i = code.lastIndexOf(".");
  return i > 0 ? code.slice(0, i) : null;
}

export function comparableName(name: string): string {
  return name
    .normalize("NFKD")
    .replace(/\p{M}/gu, "")
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .toUpperCase()
    .trim();
}

export const byCode = (a: string, b: string) => a.localeCompare(b, "es", { numeric: true });

export function amount(text: string): number | null {
  const n = Number(text.trim().replace(",", "."));
  return text.trim() && Number.isFinite(n) && n >= 0 ? n : null;
}
