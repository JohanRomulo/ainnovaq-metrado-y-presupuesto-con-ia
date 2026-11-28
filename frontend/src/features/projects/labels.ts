import type { BadgeTone } from "@/components/badge";
import type { components } from "@/lib/api/schema";

type Project = components["schemas"]["ProjectResponse"];
export type ProjectType = NonNullable<Project["type"]>;
export type ProjectStatus = NonNullable<Project["status"]>;
export type ShownStatus = ProjectStatus | "WITHOUT_DRAWINGS";

export const PROJECT_TYPES: Record<ProjectType, string> = {
  SINGLE_FAMILY: "Vivienda unifamiliar",
  MULTI_FAMILY: "Vivienda multifamiliar",
  REMODELING: "Remodelación",
};

export const STATUSES: Record<ShownStatus, { label: string; tone?: BadgeTone }> = {
  WITHOUT_DRAWINGS: { label: "Sin planos" },
  IN_TAKEOFF: { label: "En metrado", tone: "warning" },
  IN_BUDGET: { label: "En presupuesto", tone: "info" },
  DELIVERED: { label: "Entregado", tone: "success" },
};
