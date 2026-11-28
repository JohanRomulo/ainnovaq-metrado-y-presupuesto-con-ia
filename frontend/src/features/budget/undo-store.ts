import { create } from "zustand";

import type { Budget } from "./types";

export type UndoStep = { label: string; inverse: (current: Budget) => Promise<Budget> };

type UndoState = {
  steps: UndoStep[];
  push: (step: UndoStep) => void;
  pop: () => UndoStep | undefined;
  clear: () => void;
};

export const aliases = { item: new Map<number, number>(), chapter: new Map<number, number>() };

export function follow(map: Map<number, number>, id: number): number {
  let x = id;
  for (let next = map.get(x); next != null; next = map.get(x)) x = next;
  return x;
}

export const useBudgetUndo = create<UndoState>()((set, get) => ({
  steps: [],
  push: (step) => set((s) => ({ steps: [...s.steps.slice(-49), step] })),
  pop: () => {
    const steps = get().steps;
    const last = steps.at(-1);
    if (last) set({ steps: steps.slice(0, -1) });
    return last;
  },
  clear: () => {
    aliases.item.clear();
    aliases.chapter.clear();
    set({ steps: [] });
  },
}));
