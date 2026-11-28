import { className } from "@/lib/classes";
import { n2 } from "@/lib/format";

import type { Budget, BudgetAlert, BudgetContext, BudgetExclusion } from "./types";

const leadingNumber = (text: string) => text.match(/^\d+/)?.[0] ?? "";

export function alertText(a: BudgetAlert, b: Budget): string {
  switch (a.code) {
    case "PROFIT_BELOW_MINIMUM":
      return `La utilidad (${n2(b.profitPercentage)} %) está por debajo de la mínima (${n2(b.minProfitPercentage)} %): súbela para poder entregar.`;
    case "QUANTITY_REQUIRED":
      return `Pon la cantidad de ${a.message.replace(/^Enter the quantity of /, "")}.`;
    case "PENDING_SUGGESTIONS":
      return `${leadingNumber(a.message)} partidas sugeridas no están en el catálogo o no tienen costo: elige otra partida o descártalas.`;
    case "TAKEOFF_ITEMS_MISSING":
      return `${leadingNumber(a.message)} partidas del metrado no están en el presupuesto ni excluidas.`;
    case "TAKEOFF_ITEMS_REPEATED":
      return `${leadingNumber(a.message)} partidas del metrado aparecen dos veces.`;
    default:
      return a.message;
  }
}

export function exclusionText(x: BudgetExclusion, context: BudgetContext): string {
  const line = x.takeoffItemId != null ? context.lines.get(x.takeoffItemId) : undefined;
  if (line) return `${line.workItemName} · ${line.measure.toLowerCase()} de ${className(line.elementClass).toLowerCase()}`;
  return x.description;
}
