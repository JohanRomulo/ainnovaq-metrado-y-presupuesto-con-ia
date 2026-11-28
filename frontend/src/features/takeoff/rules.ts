import { FORMULAS_WITH_HEIGHT, isPlan } from "./labels";
import type { DetectedElement, ElementType, TakeoffLine, Workspace } from "./types";

export function isPending(e: DetectedElement): boolean {
  if (e.elementClass === "UNKNOWN") return true;
  if (e.elementClass === "OTHER") return false;
  return (e.reviewStatus === "REVIEW" || e.reviewStatus === "DOUBTFUL" || e.reviewStatus === "UNKNOWN") && !e.reviewed;
}

export function isSetAside(e: DetectedElement): boolean {
  return e.elementClass === "OTHER";
}

export function pendingProposals(ws: Workspace): number[] {
  return ws.elements.filter((e) => e.typeProposed).map((e) => e.id);
}

export function typesOf(ws: Workspace, elementClass: string): ElementType[] {
  return [...ws.elementTypes.values()].filter((t) => t.elementClass === elementClass);
}

export type WallType = "BEARING" | "PARTITION" | "DRYWALL" | "OTHER";

export function wallType(ws: Workspace, e: DetectedElement): WallType | null {
  if (e.elementClass !== "WALL") return null;
  const line = linesOf(ws, e).find((l) => ws.rules.get(l.takeoffRuleId)?.formula === "WALL_AREA");
  const code = line?.catalogCode ?? "";
  if (code.startsWith("OE.3.1.1.")) return "BEARING";
  if (code.startsWith("OE.3.1.3.")) return "PARTITION";
  if (code.startsWith("OE.3.1.10.")) return "DRYWALL";
  return "OTHER";
}

export function linesOf(ws: Workspace, e: DetectedElement): TakeoffLine[] {
  return (ws.linesOfElement.get(e.id) ?? []).map((id) => ws.lines.find((l) => l.id === id)).filter((l): l is TakeoffLine => !!l);
}

export function needsHeight(ws: Workspace, e: DetectedElement): boolean {
  if (e.elementTypeId == null) return false;
  for (const r of ws.rules.values()) if (r.elementTypeId === e.elementTypeId && FORMULAS_WITH_HEIGHT.has(r.formula)) return true;
  return false;
}

export function missingHeight(_ws: Workspace, e: DetectedElement): boolean {
  return e.missingData.includes("HEIGHT");
}

export function missingMeasures(e: DetectedElement): boolean {
  return e.missingData.includes("HEIGHT") || e.missingData.includes("THICKNESS");
}

export function inPlan(ws: Workspace, e: DetectedElement): boolean {
  const view = ws.views.get(e.viewId);
  return isPlan(view);
}

export function withoutLine(ws: Workspace, e: DetectedElement): boolean {
  return !isSetAside(e) && inPlan(ws, e) && !(ws.linesOfElement.get(e.id) ?? []).length;
}

const URGENCY: Record<string, number> = { UNKNOWN: 0, DOUBTFUL: 1, REVIEW: 2, OK: 3 };

export function pendingQueue(ws: Workspace): DetectedElement[] {
  const urgency = (e: DetectedElement) => (e.elementClass === "UNKNOWN" ? 0 : URGENCY[e.reviewStatus]);
  return ws.elements
    .filter(isPending)
    .sort((a, b) => urgency(a) - urgency(b) || a.confidence - b.confidence);
}

export type UnknownGroup = { key: string; label: string; guess: string | null; elements: DetectedElement[] };

const unknownCache = new WeakMap<Workspace, UnknownGroup[]>();

export function unknownGroups(ws: Workspace): UnknownGroup[] {
  const cached = unknownCache.get(ws);
  if (cached) return cached;
  const result = buildUnknownGroups(ws);
  unknownCache.set(ws, result);
  return result;
}

function buildUnknownGroups(ws: Workspace): UnknownGroup[] {
  const groups = new Map<string, DetectedElement[]>();
  for (const e of ws.elements.filter((x) => x.elementClass === "UNKNOWN")) {
    const key = e.unknownGroup ?? `id:${e.id}`;
    const list = groups.get(key);
    if (list) list.push(e);
    else groups.set(key, [e]);
  }
  return [...groups]
    .map(([key, elements]) => {
      const votes = new Map<string, number>();
      for (const e of elements) if (e.alternatives[0]) votes.set(e.alternatives[0].elementClass, (votes.get(e.alternatives[0].elementClass) ?? 0) + 1);
      const guess = [...votes].sort((a, b) => b[1] - a[1])[0]?.[0] ?? null;
      return { key, label: groupLabel(key), guess, elements };
    })
    .sort((a, b) => b.elements.length - a.elements.length);
}

const SHAPES: Record<string, string> = { LINE: "Línea", OPEN_POLYLINE: "Polilínea", CLOSED_POLYLINE: "Contorno cerrado", LINE_PAIR: "Par de líneas", HATCH: "Achurado", ARC: "Arco", CIRCLE: "Círculo", ELLIPSE: "Elipse" };

export function groupLabel(key: string): string {
  if (key.startsWith("BLOCK:")) return `Bloque «${key.slice(6)}»`;
  if (key.startsWith("SYMBOL:")) {
    const parts = key.split(":");
    const [long, short] = (parts.at(-1) ?? "").split("x");
    const layer = parts.slice(1, -2).join(":");
    return `Símbolo sin bloque de ${parts.at(-2)} trazos (${long} × ${short} m)${layer ? ` en la capa ${layer}` : ""}`;
  }
  const [type, size, ...layer] = key.split(":");
  if (!size) return "Elemento suelto";
  const [long, short] = size.split("x");
  const measure = Number(short) > 0 ? `${long} × ${short} m` : `${long} m`;
  return `${SHAPES[type] ?? type} de ${measure}${layer.length && layer.join(":") ? ` en la capa ${layer.join(":")}` : ""}`;
}
