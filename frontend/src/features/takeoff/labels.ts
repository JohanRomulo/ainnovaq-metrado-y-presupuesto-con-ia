import { type Discipline, DISCIPLINES } from "@/lib/classes";

import type { ReviewStatus, TakeoffFormula, ViewRole } from "./types";

export const VIEW_ROLES: Record<ViewRole, string> = {
  PLAN: "Planta",
  SECTION: "Corte",
  ELEVATION: "Elevación",
  DETAIL: "Detalle",
  SCHEDULE_LEGEND: "Cuadro o leyenda",
  OTHER: "Otra",
};

export const isPlan = (view: { role?: ViewRole | null } | undefined | null): boolean => view?.role === "PLAN";

export function viewKind(view: { role?: ViewRole | null; discipline?: Discipline | null }): string {
  const role = view.role ?? "OTHER";
  if (role !== "PLAN" || !view.discipline) return VIEW_ROLES[role];
  return `Planta de ${DISCIPLINES[view.discipline].toLowerCase()}`;
}

export const REVIEW_STATES: Record<ReviewStatus, { name: string; tone: "success" | "warning" | "danger" }> = {
  OK: { name: "OK", tone: "success" },
  REVIEW: { name: "Revisar", tone: "warning" },
  DOUBTFUL: { name: "Dudoso", tone: "danger" },
  UNKNOWN: { name: "No reconocido", tone: "danger" },
};

export const LINEAR_CLASSES = new Set(["COLD_WATER_PIPE", "HOT_WATER_PIPE", "DRAIN_PIPE", "ELECTRICAL_CONDUIT", "GAS_PIPE"]);

export const FORMULAS_WITH_HEIGHT = new Set<TakeoffFormula>([
  "PLAN_AREA_X_HEIGHT", "PERIMETER_X_HEIGHT", "TWO_SIDES_LENGTH_X_HEIGHT", "LENGTH_X_WIDTH_X_HEIGHT",
  "BEAM_EXPOSED_SURFACE", "WALL_AREA", "WALL_TWO_FACES", "OPENING_AREA", "STEEL_BY_RATIO",
]);

export const FORMULAS: Record<TakeoffFormula, string> = {
  PLAN_AREA_X_HEIGHT: "área en planta × altura",
  PLAN_AREA: "área en planta",
  PERIMETER_X_HEIGHT: "perímetro × altura",
  TWO_SIDES_LENGTH_X_HEIGHT: "2 × largo × altura",
  LENGTH_X_WIDTH_X_HEIGHT: "largo × ancho × altura",
  BEAM_EXPOSED_SURFACE: "largo × (ancho + 2 × altura)",
  WALL_AREA: "largo × altura − vanos",
  WALL_TWO_FACES: "2 × (largo × altura − vanos)",
  OPENING_AREA: "ancho × altura",
  LENGTH: "largo",
  COUNT: "1 por elemento",
  STEEL_BY_RATIO: "volumen de concreto × cuantía",
};
