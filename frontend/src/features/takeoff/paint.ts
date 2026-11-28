import { classColor } from "@/lib/classes";

import { isPending, isSetAside, linesOf, missingMeasures, needsHeight, typesOf, wallType, type WallType, withoutLine } from "./rules";
import type { ColorMode } from "./store";
import type { DetectedElement, ReviewStatus, Workspace } from "./types";

export type Theme = "dark" | "light";

export type Filters = {
  hiddenClasses: Set<string>;
  states: Set<ReviewStatus>;
  showSetAside: boolean;
  search: string;
};

export function isVisible(e: DetectedElement, f: Filters): boolean {
  if (isSetAside(e) && !f.showSetAside) return false;
  if (!isSetAside(e) && f.hiddenClasses.has(e.elementClass)) return false;
  if (!f.states.has(e.reviewStatus)) return false;
  if (f.search) {
    const q = f.search.toLowerCase();
    if (![e.sourceLayer, e.blockName, ...e.handles].some((x) => x && x.toLowerCase().includes(q))) return false;
  }
  return true;
}

const LINE_COLORS = ["#60a5fa", "#f59e0b", "#34d399", "#f472b6", "#a78bfa", "#facc15", "#22d3ee", "#fb7185", "#a3e635", "#fb923c", "#818cf8", "#2dd4bf"];

export function lineColor(workItemId: number): string {
  return LINE_COLORS[Math.abs(workItemId) % LINE_COLORS.length];
}

const green = (t: Theme) => (t === "light" ? "#16a34a" : "#22c55e");

export const WALL_COLORS: Record<WallType, string> = { BEARING: "#3b82f6", PARTITION: "#f59e0b", DRYWALL: "#ec4899", OTHER: "#a1a1aa" };
const grey = (t: Theme) => (t === "light" ? "#a1a1aa" : "#52525b");

export type ElementCorrection = "PARTIAL" | "EXCLUDED";

export const PARTIAL_FORMULAS = new Set(["PERIMETER_X_HEIGHT", "BEAM_EXPOSED_SURFACE", "WALL_TWO_FACES", "TWO_SIDES_LENGTH_X_HEIGHT"]);

export function canBePartial(ws: Workspace, e: DetectedElement): boolean {
  return linesOf(ws, e).some((l) => PARTIAL_FORMULAS.has(ws.rules.get(l.takeoffRuleId)?.formula ?? ""));
}

export function elementColor(ws: Workspace, e: DetectedElement, mode: ColorMode, theme: Theme, corrected?: Map<number, ElementCorrection>): string {
  if (isSetAside(e) && mode !== "change") return theme === "light" ? "#a1a1aa" : "#71717a";
  switch (mode) {
    case "status":
      return e.reviewed ? green(theme) : { OK: green(theme), REVIEW: "#f59e0b", DOUBTFUL: "#ef4444", UNKNOWN: "#a855f7" }[e.reviewStatus];
    case "height":
      if (missingMeasures(e)) return "#ef4444";
      if (e.missingData.includes("TYPE")) return "#f59e0b";
      return needsHeight(ws, e) || typesOf(ws, e.elementClass).length > 1 ? "#22c55e" : grey(theme);
    case "line": {
      const line = linesOf(ws, e)[0];
      return line ? lineColor(line.workItemId) : grey(theme);
    }
    case "wall": {
      const type = wallType(ws, e);
      return type ? WALL_COLORS[type] : grey(theme);
    }
    case "sides": {
      const c = corrected?.get(e.id);
      if (c === "PARTIAL") return "#f59e0b";
      if (c === "EXCLUDED") return "#ef4444";
      return canBePartial(ws, e) ? green(theme) : grey(theme);
    }
    default:
      return classColor(e.elementClass, theme);
  }
}

export type PaintState = {
  mode: ColorMode;
  withoutLine: boolean;
  selection: Set<number>;
  highlighted: Set<number> | null;
  focusing?: boolean;
  onlyHighlighted?: boolean;
  changes: Map<number, "NEW" | "MODIFIED" | "REMOVED">;
};

const TINY = 0.15;
const sizes = new WeakMap<DetectedElement, number>();

function sizeOf(e: DetectedElement): number {
  let size = sizes.get(e);
  if (size === undefined) {
    const xs = e.outline.map((p) => p[0]);
    const ys = e.outline.map((p) => p[1]);
    size = xs.length ? Math.max(Math.max(...xs) - Math.min(...xs), Math.max(...ys) - Math.min(...ys)) : 0;
    sizes.set(e, size);
  }
  return size;
}

export function elementClasses(ws: Workspace, e: DetectedElement, p: PaintState): string {
  const c: string[] = [];
  const pending = isPending(e);
  if (pending && e.reviewStatus === "REVIEW") c.push("review");
  if (pending && (e.reviewStatus === "DOUBTFUL" || e.elementClass === "UNKNOWN")) c.push(sizeOf(e) < TINY ? "tiny" : "doubtful");
  if (e.elementClass === "OTHER") c.push("other");
  if (e.handles.length === 0) c.push("manual");
  const selected = p.selection.has(e.id);
  if (isSetAside(e) && !selected) c.push("set-aside");
  if (selected) c.push("selected");
  if (p.highlighted?.has(e.id)) c.push("highlighted");
  const off = (p.highlighted && !p.highlighted.has(e.id) && !selected) || (p.withoutLine && !withoutLine(ws, e));
  if (p.withoutLine && withoutLine(ws, e)) c.push("without-line");
  if (p.focusing) {
    if (!p.highlighted?.has(e.id)) c.push("dimmed", "unfocused");
    else if (!selected) c.push("focus-other");
  } else if (p.mode === "change") {
    const change = p.changes.get(e.id);
    if (change === "NEW") c.push("change-new");
    else if (change === "MODIFIED") c.push("change-modified");
    else c.push("dimmed");
  } else if (off) {
    c.push("dimmed");
  }
  if (p.onlyHighlighted && p.highlighted && !p.highlighted.has(e.id) && !selected) c.push("locked");
  return c.join(" ");
}
