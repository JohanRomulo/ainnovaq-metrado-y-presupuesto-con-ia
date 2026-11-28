import { create } from "zustand";

export type UndoStep = { label: string; inverse: () => Promise<unknown> };

type UndoState = {
  steps: UndoStep[];
  push: (step: UndoStep) => void;
  pop: () => UndoStep | undefined;
  clear: () => void;
};

export const useUndoStore = create<UndoState>()((set, get) => ({
  steps: [],
  push: (step) => set((s) => ({ steps: [...s.steps.slice(-49), step] })),
  pop: () => {
    const steps = get().steps;
    const last = steps.at(-1);
    if (last) set({ steps: steps.slice(0, -1) });
    return last;
  },
  clear: () => set({ steps: [] }),
}));
