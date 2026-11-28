import type { BadgeTone } from "@/components/badge";

import type { Budget, BudgetChapter, BudgetIndex, BudgetItem, BudgetOrigin, Specialty } from "./types";

const SPECIALTY_OF_CODE: Record<string, Specialty> = { "1": "PRELIMINARY", "2": "STRUCTURES", "3": "ARCHITECTURE", "4": "PLUMBING", "5": "ELECTRICAL" };

export const SPECIALTIES: Record<Specialty, { name: string; short: string; color: string }> = {
  PRELIMINARY: { name: "Obras provisionales", short: "Provisionales", color: "#a1a1aa" },
  STRUCTURES: { name: "Estructuras", short: "Estructuras", color: "#60a5fa" },
  ARCHITECTURE: { name: "Arquitectura", short: "Arquitectura", color: "#f59e0b" },
  PLUMBING: { name: "Instalaciones sanitarias", short: "Sanitarias", color: "#2dd4bf" },
  ELECTRICAL: { name: "Instalaciones eléctricas", short: "Eléctricas", color: "#facc15" },
};

export const SHEET_VIEWS: Specialty[] = ["STRUCTURES", "ARCHITECTURE", "PLUMBING", "ELECTRICAL"];

export const ORIGINS: Record<BudgetOrigin, { tone?: BadgeTone; label: string; title: string }> = {
  TAKEOFF: { tone: "info", label: "Metrado", title: "Sale de la planilla de metrado" },
  SUGGESTED: { tone: "violet", label: "Sugerida", title: "La propone el sistema con sus reglas" },
  MANUAL: { label: "Manual", title: "La agregaste tú" },
};

export function rootOf(index: BudgetIndex, c: BudgetChapter): BudgetChapter {
  let x = c;
  for (let p = index.parentOf.get(x.id); p; p = index.parentOf.get(x.id)) x = p;
  return x;
}

export function specialtyOf(index: BudgetIndex, c: BudgetChapter): Specialty {
  const code = rootOf(index, c).code ?? "";
  return SPECIALTY_OF_CODE[code.split(".")[0]] ?? "PRELIMINARY";
}

export function costBySpecialty(b: Budget, index: BudgetIndex): [Specialty, number][] {
  const sums = new Map<Specialty, number>();
  for (const c of b.chapters) {
    const s = specialtyOf(index, c);
    sums.set(s, (sums.get(s) ?? 0) + c.subtotal);
  }
  return (Object.keys(SPECIALTIES) as Specialty[]).filter((s) => sums.has(s)).map((s) => [s, sums.get(s)!]);
}

export function matches(i: BudgetItem, search: string): boolean {
  const q = search.toLowerCase();
  return !q || i.name.toLowerCase().includes(q) || i.catalogCode.toLowerCase().includes(q) || i.number.includes(q);
}

export function hasMatch(c: BudgetChapter, search: string): boolean {
  return c.items.some((i) => matches(i, search)) || c.chapters.some((h) => hasMatch(h, search));
}

export function countItems(c: BudgetChapter): number {
  return c.items.length + c.chapters.reduce((n, h) => n + countItems(h), 0);
}

export const share = (b: Budget, amount: number) => (b.directCost ? (amount / b.directCost) * 100 : 0);
