import { useQuery } from "@tanstack/react-query";

import type { BadgeTone } from "@/components/badge";
import { api, unwrap } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { n2 } from "@/lib/format";

type Schemas = components["schemas"];
export type CatalogImport = Schemas["ImportResponse"];
export type ImportSummary = Schemas["Summary"];
export type ImportRow = Schemas["RowResponse"];

export const importsKey = ["catalog-imports"] as const;
export const previewKey = (id: number) => ["catalog-import", id] as const;
export const rowsKey = (id: number) => ["catalog-import-rows", id] as const;

export function useImports() {
  return useQuery({ queryKey: importsKey, queryFn: () => unwrap(api.GET("/api/catalog/imports")) });
}

export function usePreview(id: number) {
  return useQuery({ queryKey: previewKey(id), queryFn: () => unwrap(api.GET("/api/catalog/imports/{id}", { params: { path: { id } } })) });
}

const PAGE = 500;

export function useRows(id: number) {
  return useQuery({
    queryKey: rowsKey(id),
    placeholderData: (previous) => previous,
    queryFn: async () => {
      const page = (n: number) => unwrap(api.GET("/api/catalog/imports/{id}/rows", { params: { path: { id }, query: { page: n, size: PAGE } } }));
      const first = await page(0);
      const rest = await Promise.all(Array.from({ length: Math.max(0, (first.totalPages ?? 1) - 1) }, (_, k) => page(k + 1)));
      return [first, ...rest].flatMap((p) => p.content ?? []);
    },
  });
}

export type RowKind = "ERROR" | "EXCLUDED" | "WARNING" | "NEW" | "CHANGED" | "UPDATED" | "OK";

export function rowKind(r: ImportRow): RowKind {
  if (!r.included) return "EXCLUDED";
  if (r.issues?.some((i) => i.level === "ERROR")) return "ERROR";
  if (r.issues?.some((i) => i.level === "WARNING")) return "WARNING";
  if (r.change === "NEW") return "NEW";
  if (r.costChanged) return "CHANGED";
  if (r.change === "UPDATED") return "UPDATED";
  return "OK";
}

export const ROW_KINDS: Record<RowKind, { label: string; tone?: BadgeTone }> = {
  OK: { label: "Sin cambios" },
  CHANGED: { label: "Cambia el precio", tone: "info" },
  UPDATED: { label: "Cambia", tone: "info" },
  NEW: { label: "Nueva", tone: "success" },
  WARNING: { label: "Aviso", tone: "warning" },
  ERROR: { label: "Error", tone: "danger" },
  EXCLUDED: { label: "Excluida" },
};

export const FILTERS: { key: RowKind | ""; label: string; of: RowKind[] }[] = [
  { key: "", label: "Todas", of: [] },
  { key: "ERROR", label: "Errores", of: ["ERROR"] },
  { key: "WARNING", label: "Avisos", of: ["WARNING"] },
  { key: "CHANGED", label: "Cambian de precio", of: ["CHANGED", "UPDATED"] },
  { key: "NEW", label: "Nuevas", of: ["NEW"] },
  { key: "EXCLUDED", label: "Excluidas", of: ["EXCLUDED"] },
];

const ISSUES: Record<string, (r: ImportRow) => string> = {
  MISSING_CODE: () => "La fila no tiene código: escríbelo o excluye la fila",
  INVALID_CODE: (r) => `«${r.code ?? r.rawCode ?? ""}» no es un código como OE.2.3.7`,
  CODE_FIXED: (r) => `El código «${r.rawCode}» se leyó como «${r.code}»`,
  DUPLICATE_CODE: (r) => `El código ${r.code} ya está en una fila anterior`,
  MISSING_NAME: () => "La fila no tiene nombre",
  NAME_TOO_LONG: () => "El nombre es demasiado largo",
  GROUP_MARKED_AS_ITEM: () => "Parece un grupo: no tiene unidad ni precio",
  ITEM_NEEDS_GROUP: (r) => `Una partida necesita un grupo: ${r.code} es código de capítulo`,
  CODE_IS_GROUP: (r) => `${r.code} es un grupo del catálogo`,
  ITEM_HAS_CHILDREN: (r) => `Hay filas bajo ${r.code}: debe ser un grupo`,
  CODE_IS_WORK_ITEM: (r) => `${r.code} es una partida del catálogo`,
  MISSING_UNIT: () => "La partida no tiene unidad",
  INVALID_COST: () => "Un costo no es un número",
  MISSING_COST: () => "La partida no tiene costo unitario",
  NEGATIVE_COST: () => "Los costos no pueden ser negativos",
  COST_BREAKDOWN_MISMATCH: (r) =>
    `Mano de obra + materiales + equipo = ${n2((r.laborCost ?? 0) + (r.materialsCost ?? 0) + (r.equipmentCost ?? 0))}, el costo es ${n2(r.totalCost)}`,
  UNIT_CHANGED: (r) => `El catálogo la mide en ${r.previousUnit}; los metrados anteriores mantienen esa unidad`,
};

export function rowDetail(r: ImportRow): string[] {
  const lines = (r.issues ?? []).map((i) => ISSUES[i.code ?? ""]?.(r) ?? i.message ?? "");
  if (r.included && r.costChanged && r.change !== "NEW") lines.push(`Precio ${n2(r.previousTotalCost)} → ${n2(r.totalCost)}`);
  if (r.previousName) lines.push(`Antes: ${r.previousName}`);
  if (r.previousGroupCode) lines.push(`Antes en el grupo ${r.previousGroupCode}`);
  if (r.included && r.change === "NEW" && !lines.length) lines.push(r.kind === "GROUP" ? "Grupo nuevo en el catálogo" : "Partida nueva en el catálogo");
  if (!r.included && !lines.length) lines.push("Fuera de las familias que se importan (OE); se puede incluir");
  return lines;
}
