import { className } from "@/lib/classes";
import { n2 } from "@/lib/format";

import type { Contribution } from "./actions";
import { FORMULAS_WITH_HEIGHT } from "./labels";
import type { DetectedElement, TakeoffAlert, TakeoffFormula } from "./types";

export function contributionText(formula: TakeoffFormula, c: Contribution, e: DetectedElement): { text: string; missingHeight: boolean } {
  const missingHeight = FORMULAS_WITH_HEIGHT.has(formula) && e.height == null && formula !== "STEEL_BY_RATIO";
  const h = missingHeight ? "h" : n2(c.height);
  const openings = c.openings ? ` ${c.openings < 0 ? "−" : "+"} ${n2(Math.abs(c.openings))} vanos` : "";
  const texts: Record<TakeoffFormula, string> = {
    PLAN_AREA_X_HEIGHT: `${n2(c.planArea)} m² × ${h} m`,
    PLAN_AREA: `${n2(c.planArea)} m²`,
    PERIMETER_X_HEIGHT: `${n2(c.perimeter)} m × ${h} m`,
    TWO_SIDES_LENGTH_X_HEIGHT: `2 × ${n2(c.length)} × ${h}`,
    LENGTH_X_WIDTH_X_HEIGHT: `${n2(c.length)} × ${n2(c.width)} × ${h}`,
    BEAM_EXPOSED_SURFACE: `${n2(c.length)} × (${n2(c.width)} + 2 × ${h})`,
    WALL_AREA: `${n2(c.length)} × ${h}${openings}`,
    WALL_TWO_FACES: `2 × (${n2(c.length)} × ${h}${openings})`,
    OPENING_AREA: `${n2(c.length)} × ${h}`,
    LENGTH: `${n2(c.length)} m`,
    COUNT: "1",
    STEEL_BY_RATIO: `${n2(c.volume)} m³ × ${n2(c.ratio)} kg/m³`,
  };
  return { text: texts[formula], missingHeight };
}

export function alertText(a: TakeoffAlert, e?: DetectedElement): string {
  const name = e ? className(e.elementClass).toLowerCase() : "";
  const texts: Record<string, string> = {
    MISSING_PARAMETER: `Falta la altura de ${name ? `este ${name}` : "este elemento"}: cuenta 0 hasta que se ponga.`,
    REVIEW_PENDING: "Revisa la clase que propuso la IA.",
    DOUBTFUL_NOT_REVIEWED: "La IA duda: hay que revisarlo antes de aprobar.",
    UNKNOWN_NOT_CLASSIFIED: "La IA no lo reconoce: dale una clase antes de aprobar.",
    OPENING_WITHOUT_WALL: "Esta abertura no toca ningún muro: no se descuenta de ninguno.",
    NO_TAKEOFF_RULE: "La clase no tiene regla de metrado.",
    OTHER_SPECIALTY: `${name ? `Este ${name}` : "Este elemento"} está en una vista de otra especialidad: se metra en las láminas de la suya.`,
    MISSING_WORK_ITEM: "Falta la partida en el catálogo.",
    MISSING_THICKNESS: `Falta el ancho de ${name ? `este ${name}` : "este elemento"}: está dibujado como una línea y cuenta 0.`,
    DEDUCTION_TOO_LARGE: "Los descuentos de esta partida superan su cantidad: corrige las filas de sustento.",
    WORK_ITEM_OTHER_GROUP: "La partida elegida es de otro grupo del catálogo que su medida: revisa que sea la correcta.",
  };
  return texts[a.code] ?? a.message;
}
